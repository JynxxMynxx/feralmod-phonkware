package feralmod.logging;

import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.io.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/** Immutable JSON lines only. Bounded producer queue, single disk worker, no deletion/telemetry. */
public final class EncounterWriter implements AutoCloseable {
    private final ThreadPoolExecutor worker;
    private final Path directory;
    private final long byteLimit;
    private long bytes;
    private final Map<UUID, Output> outputs = new HashMap<>();
    private final AtomicLong dropped = new AtomicLong();
    private volatile String error;
    private boolean closed;
    private final String context;
    private static final int SEGMENT_LINES = 10000;
    private static final class Output {
        final UUID id; final String name; final boolean self;
        BufferedWriter writer; int segment, lines; long events;
        Output(UUID id, String name, boolean self) { this.id = id; this.name = name; this.self = self; }
    }
    public EncounterWriter(Path root, long byteLimit, String context) {
        this.directory = root.resolve(Instant.now().toString().replace(':', '-') + "-" + UUID.randomUUID());
        this.byteLimit = byteLimit; this.context = context;
        worker = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(4096), r -> {
            Thread t = new Thread(r, "Feralmod encounter writer"); t.setDaemon(true); return t;
        });
    }
    public String error() { return error; }
    public long dropped() { return dropped.get(); }
    public Path directory() { return directory; }
    public synchronized void event(UUID id, String name, boolean self, String json) {
        if (closed || error != null) { dropped.incrementAndGet(); return; }
        try { worker.execute(() -> write(id, name, self, json)); }
        catch (RejectedExecutionException e) { dropped.incrementAndGet(); }
    }
    private void write(UUID id, String name, boolean self, String json) {
        if (error != null) { dropped.incrementAndGet(); return; }
        try {
            byte[] encoded = (json + "\n").getBytes(StandardCharsets.UTF_8);
            if (bytes + encoded.length > byteLimit) { error = "Encounter storage limit reached"; dropped.incrementAndGet(); return; }
            Files.createDirectories(directory);
            Output out = outputs.get(id);
            if (out == null) {
                if (outputs.size() >= 256) { dropped.incrementAndGet(); return; }
                out = new Output(id, name, self); outputs.put(id, out);
            }
            if (out.writer == null || out.lines >= SEGMENT_LINES) {
                if (out.writer != null) out.writer.close();
                out.segment++; out.lines = 0;
                out.writer = Files.newBufferedWriter(directory.resolve(id + "-" + out.segment + ".jsonl"), StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
            }
            out.writer.write(json); out.writer.newLine(); out.lines++; out.events++; bytes += encoded.length;
            if (out.lines % 20 == 0) out.writer.flush();
        } catch (IOException e) { error = "Encounter write failure: " + e.getClass().getSimpleName(); dropped.incrementAndGet(); }
    }
    public synchronized void finish(String reason) {
        if (closed) return;
        closed = true;
        // A reserved finalizer thread joins the bounded worker before writing reports; never blocks the game thread.
        worker.shutdown();
        Thread finalizer = new Thread(() -> {
            try {
                if (!worker.awaitTermination(30, TimeUnit.SECONDS)) { error = "Writer shutdown timed out"; return; }
                for (Output out : outputs.values()) {
                    if (out.writer != null) out.writer.close();
                    StringBuilder report = new StringBuilder("# Packet Logger — Feralmod Phonkware 2.0.0\n\n")
                        .append("Player UUID: ").append(out.id).append("\n\nDisplay name (JSON escaped): `")
                        .append(out.name.replace("`", "")).append("`\n\nLocal player: ").append(out.self)
                        .append("\n\nContext: ").append(context).append("\n\nClose reason: ").append(reason)
                        .append("\n\nEvents: ").append(out.events).append("; encounter-wide dropped events: ").append(dropped.get())
                        .append("\n\nError: ").append(error == null ? "none" : error)
                        .append("\n\n## Capture capabilities and limitations\n\n")
                        .append("One client-entity-state sample per tick while qualifying; inbound relative movement, position sync/teleport, velocity, head rotation, animation, status, removal, passenger association and correction events. Fields are explicitly extracted; no outbound packets, chat, inventory contents, credentials or arbitrary payloads. Equipment item types and visible effects are client samples.\n\n")
                        .append("Samples are interpolated/client-derived, not server ticks or another player's outbound packets. Relative deltas use 1/4096 blocks; no absolute server position is fabricated without a baseline. Arrival timing is not a remote simulation clock. A gap or teleport invalidates speed inference. Local-player samples are predicted, not an exact remote view. No client/module identification is established.\n\n## Full event timeline\n\n");
                    for (int i = 1; i <= out.segment; i++) report.append("- [Segment ").append(i).append("](").append(out.id).append('-').append(i).append(".jsonl)\n");
                    Files.writeString(directory.resolve(out.id + ".md"), report, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
                }
            } catch (IOException | InterruptedException e) { error = "Report finalization failed: " + e.getClass().getSimpleName(); }
        }, "Feralmod report finalizer");
        finalizer.setDaemon(false); finalizer.start();
    }
    @Override public void close() { finish("Closed"); }
}

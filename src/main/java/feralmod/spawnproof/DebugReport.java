package feralmod.spawnproof;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Map;

/** Optional bounded per-run log. All entry points are safe for packet-thread observations. */
public final class DebugReport {
    private final String title;
    private final String prefix;
    public DebugReport() { this("Advanced Spawn Proofer", "spawnproofer"); }
    public DebugReport(String title, String prefix) { this.title = title; this.prefix = prefix; }
    private static final int LIMIT = 500;
    private final Instant started = Instant.now();
    private final ArrayDeque<String> events = new ArrayDeque<>();
    private final Map<String, Long> counters = new LinkedHashMap<>();
    private final Map<String, String> details = new LinkedHashMap<>();
    private long dropped;
    private boolean written;

    public synchronized void detail(String key, Object value) { details.put(key, String.valueOf(value)); }
    public synchronized void count(String key) { counters.merge(key, 1L, Long::sum); }
    public synchronized void event(long tick, String message) {
        if (events.size() == LIMIT) { events.removeFirst(); dropped++; }
        events.addLast("tick " + tick + " | " + message.replace('\n', ' ').replace('\r', ' '));
    }
    public synchronized void exception(long tick, Throwable error) {
        StringWriter trace = new StringWriter();
        error.printStackTrace(new PrintWriter(trace));
        detail("Last exception", trace.toString().substring(0, Math.min(trace.toString().length(), 16000)));
        count("exceptions");
        event(tick, error.toString());
    }
    public synchronized Path write(Path directory, String reason) throws IOException {
        if (written) return null;
        Files.createDirectories(directory);
        String stamp = DateTimeFormatter.ofPattern("uuuu-MM-dd_HH-mm-ss-SSS").withZone(ZoneOffset.UTC).format(started);
        // createTempFile adds a suffix to avoid overwriting runs with identical timestamps.
        Path file = Files.createTempFile(directory, prefix + "-" + stamp + "-", ".md");
        Files.writeString(file, markdown(reason), StandardCharsets.UTF_8);
        written = true;
        return file;
    }
    public synchronized String markdown(String reason) {
        StringBuilder out = new StringBuilder("# " + title + " debug report\n\n");
        out.append("Started (UTC): ").append(started).append("\n\nEnded (UTC): ").append(Instant.now())
            .append("\n\nDeactivation reason: ").append(reason.replace('\n', ' ')).append("\n\n");
        details.forEach((key, value) -> out.append("## ").append(key).append("\n\n```text\n")
            .append(value.replace("```", "'''" )).append("\n```\n\n"));
        out.append("## Counters\n\n");
        counters.forEach((key, value) -> out.append("- ").append(key).append(": ").append(value).append('\n'));
        out.append("\n## Recent events\n\nOlder events dropped: ").append(dropped).append("\n\n```text\n");
        events.forEach(line -> out.append(line.replace("```", "'''" )).append('\n'));
        return out.append("```\n").toString();
    }
}

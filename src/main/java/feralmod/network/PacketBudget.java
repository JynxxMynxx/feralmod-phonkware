package feralmod.network;

import java.util.ArrayDeque;
import java.util.EnumMap;
import java.util.function.LongSupplier;

/** Thread-safe, bounded rolling windows. Time is monotonic milliseconds, never client ticks. */
public final class PacketBudget {
    public enum Kind { GLOBAL, CLICK, BLOCK, OFFHAND, CRAFT }
    private record Window(int limit, long millis, ArrayDeque<Long> sent) {}
    private final EnumMap<Kind, Window> windows = new EnumMap<>(Kind.class);
    private final LongSupplier clock;
    public PacketBudget() { this(() -> System.nanoTime() / 1_000_000L); }
    public PacketBudget(LongSupplier clock) { this.clock = clock; }
    public synchronized void configure(Kind kind, int limit, long millis) {
        if (limit < 1 || millis < 1) throw new IllegalArgumentException("Positive budget required");
        Window old = windows.get(kind);
        windows.put(kind, new Window(limit, millis, old == null ? new ArrayDeque<>() : old.sent));
    }
    private void expire(Window window, long now) {
        while (!window.sent.isEmpty() && now - window.sent.peekFirst() >= window.millis) window.sent.removeFirst();
    }
    public synchronized boolean available(Kind kind, int headroom) {
        Window w = windows.get(kind);
        if (w == null) return true;
        expire(w, clock.getAsLong());
        return w.sent.size() + headroom < w.limit;
    }
    public synchronized boolean take(Kind kind) {
        Window w = windows.get(kind);
        if (w == null) return true;
        long now = clock.getAsLong();
        expire(w, now);
        if (w.sent.size() >= w.limit) return false;
        w.sent.addLast(now);
        return true;
    }
    public synchronized int used(Kind kind) {
        Window w = windows.get(kind);
        if (w == null) return 0;
        expire(w, clock.getAsLong());
        return w.sent.size();
    }
}

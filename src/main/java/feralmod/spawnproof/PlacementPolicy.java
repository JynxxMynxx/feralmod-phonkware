package feralmod.spawnproof;

/** Shared bounded scheduling rules; pending server acknowledgements are not movement holds. */
public final class PlacementPolicy {
    private PlacementPolicy() {}
    public static boolean retryable(int attempts) { return attempts < 3; }
    public static boolean canSchedule(long now, long nextClick, int pending) {
        return now >= nextClick && pending < 2;
    }
    public static int clickInterval(int configured, int baritone) {
        return Math.max(1, Math.max(configured, baritone));
    }
}

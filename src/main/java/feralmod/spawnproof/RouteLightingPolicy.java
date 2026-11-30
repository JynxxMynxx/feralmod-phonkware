package feralmod.spawnproof;

/** Lighting can service a retained route, but cannot repeatedly stop at the same location. */
public final class RouteLightingPolicy {
    private int releasedAt = -1000;
    private double x, y, z;
    private boolean released;
    public void reset() { releasedAt = -1000; released = false; }
    public void released(int tick, double x, double y, double z) {
        releasedAt = tick; this.x = x; this.y = y; this.z = z; released = true;
    }
    public boolean ready(int tick, double x, double y, double z) {
        if (!released) return true;
        double distance = (x-this.x)*(x-this.x) + (y-this.y)*(y-this.y) + (z-this.z)*(z-this.z);
        return tick - releasedAt >= 8 && (distance >= 4 || tick - releasedAt >= 40);
    }
    public static double destinationScore(double distanceSquared, double heightDifference) {
        return distanceSquared + 16 * heightDifference * heightDifference;
    }
}

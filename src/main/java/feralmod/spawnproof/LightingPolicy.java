package feralmod.spawnproof;

/** Light is measured after placement; spacing is a soft preference, never a coverage veto. */
public final class LightingPolicy {
    private LightingPolicy() {}
    public static boolean dark(boolean drySurface, int blockLight, int minimum) { return drySurface && blockLight < minimum; }
    public static double spacingPenalty(double nearestSquared, int preferred) {
        return Math.max(0, preferred * preferred - nearestSquared);
    }
}

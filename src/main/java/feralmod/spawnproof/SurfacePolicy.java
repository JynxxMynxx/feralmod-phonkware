package feralmod.spawnproof;

/** Structural coverage, deliberately independent of sky/block light and time of day. */
public final class SurfacePolicy {
    private SurfacePolicy() {}
    public static boolean needsCap(boolean supportFluid, boolean destinationFluid,
                                   boolean opaque, boolean fullTop, boolean destinationClear) {
        return !supportFluid && !destinationFluid && opaque && fullTop && destinationClear;
    }
    /** Opportunistic placement must not interrupt a healthy active route. */
    public static boolean serviceNearby(boolean travelling, boolean alreadyHolding) {
        return !travelling || alreadyHolding;
    }
}

package feralmod.spawnproof;

/** Conservative local reservation, not proof that a pending light will illuminate through walls. */
public final class LightingReservation {
    private LightingReservation() {}
    public static boolean blocks(double squaredDistance) { return squaredDistance <= 225; }
    public static boolean settled(int tick, int expires) { return tick >= expires; }
}

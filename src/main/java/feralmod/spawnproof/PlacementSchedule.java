package feralmod.spawnproof;

/** Separates interaction pacing from travel hysteresis; never holds a route just for cooldown. */
public final class PlacementSchedule {
    private boolean holding;
    private int travelUntil;
    private int holdSince;
    public void reset() { holding = false; travelUntil = holdSince = 0; }
    public boolean yieldToTravel(int tick, boolean travelling) { return travelling && holding && tick - holdSince >= 6; }
    public boolean ready(int tick, int nextPlacement, boolean travelling) {
        return tick >= nextPlacement && (!travelling || holding || tick >= travelUntil);
    }
    public boolean holding() { return holding; }
    public boolean request(boolean requested, int tick, boolean travelling) {
        boolean changed = holding != requested;
        if (holding && !requested && travelling) travelUntil = tick + 8;
        if (!holding && requested) holdSince = tick;
        holding = requested;
        return changed;
    }
}

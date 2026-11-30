package feralmod.spawnproof;

/** A queued rotation is not a sent interaction. Outcomes are reconciled by the next coordinator tick. */
public final class PlacementAttempt {
    private final int queuedAt;
    private int interactedAt = -1;
    public PlacementAttempt(int tick) { queuedAt = tick; }
    public void interacted(int tick) { interactedAt = tick; }
    public boolean invoked() { return interactedAt >= 0; }
    public boolean expired(int tick) { return invoked() && tick - interactedAt >= 40; }
    public boolean queueExpired(int tick) { return !invoked() && tick - queuedAt >= 40; }
}

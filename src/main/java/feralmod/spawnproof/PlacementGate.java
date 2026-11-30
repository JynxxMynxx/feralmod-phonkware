package feralmod.spawnproof;

/** Handshake: a request is not a grant; Baritone must acknowledge a safe pre-execution pause. */
public final class PlacementGate {
    private boolean requested, granted, mutating;
    public void request(boolean value) { requested = value; if (!value) granted = false; }
    public void mutationStarted() { mutating = true; granted = false; }
    public void mutationFinished() { mutating = false; }
    public boolean acknowledge(boolean safe, boolean confirmationsPending) {
        granted = requested && safe && !mutating && !confirmationsPending;
        return granted;
    }
    public boolean granted() { return requested && granted && !mutating; }
    public boolean mutating() { return mutating; }
    public void reset() { requested = granted = mutating = false; }
}

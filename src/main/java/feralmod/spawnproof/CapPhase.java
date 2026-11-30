package feralmod.spawnproof;

/** A pause must survive one complete process/input tick before a cap can be prepared. */
public final class CapPhase {
    public enum State { IDLE, REQUESTING_SAFE_PAUSE, AIMING, CLICK_REQUESTED, WAITING_FOR_SERVER_CONFIRMATION, RESUME_ROUTE }
    private State state = State.IDLE;
    private long pausedAt = -1;
    public State state() { return state; }
    public void queue() { state = State.REQUESTING_SAFE_PAUSE; pausedAt = -1; }
    public boolean paused(long tick, boolean safe) {
        if (!safe) { pausedAt = -1; state = State.REQUESTING_SAFE_PAUSE; return false; }
        if (pausedAt < 0) { pausedAt = tick; return false; }
        if (tick <= pausedAt) return false;
        if (state == State.REQUESTING_SAFE_PAUSE) state = State.AIMING;
        return true;
    }
    public void clickRequested() { state = State.CLICK_REQUESTED; }
    public void dispatched() { state = State.WAITING_FOR_SERVER_CONFIRMATION; }
    public void resume() { state = State.RESUME_ROUTE; pausedAt = -1; }
    public void reset() { state = State.IDLE; pausedAt = -1; }
}

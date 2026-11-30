package feralmod.spawnproof;

/** Bounded retries with backoff; progress resets the stall clock, not the retry budget. */
public final class RouteRecovery {
    private int attempts, wait, idle;
    private boolean exhausted;
    public void reset() { attempts = wait = idle = 0; exhausted = false; }
    public void failure() {
        idle = 0;
        if (++attempts > 3) exhausted = true;
        else wait = 10 * attempts;
    }
    public void tick(boolean paused, boolean progress) {
        if (progress) idle = 0;
        if (paused || exhausted) return;
        if (wait > 0) { wait--; return; }
        if (!progress && ++idle >= 200) failure();
    }
    public boolean waiting() { return wait > 0; }
    public boolean exhausted() { return exhausted; }
}

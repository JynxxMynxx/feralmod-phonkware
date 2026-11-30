package feralmod.spawnproof;

/** Missing executors must not leave a logical route permanently busy. */
public final class IdleRouteWatch {
    private int idle;
    public boolean tick(boolean route, boolean executor, boolean calculating, boolean held, boolean arrived) {
        if (!route || executor || calculating || held || arrived) { idle = 0; return false; }
        if (++idle < 20) return false;
        idle = 0; return true;
    }
    public void reset() { idle = 0; }
}

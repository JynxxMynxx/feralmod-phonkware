package feralmod;

/** Explicit disarmed state; initial client health cannot satisfy recovery without server sync. */
public final class HealthRecovery {
    private boolean synced, armed;
    private int healthyTicks;
    public void reset() { synced = armed = false; healthyTicks = 0; }
    public void synchronizedHealth() { synced = true; }
    public boolean tick(float health, float logout, float threshold, int stableTicks) {
        if (!synced || health <= 0 || threshold <= logout && logout > 0 || health < threshold) healthyTicks = 0;
        else if (++healthyTicks >= stableTicks) armed = true;
        return armed;
    }
    public boolean armed() { return armed; }
}

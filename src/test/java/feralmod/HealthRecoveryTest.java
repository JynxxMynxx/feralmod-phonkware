package feralmod;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HealthRecoveryTest {
    @Test void initialClientHealthCannotArmWithoutServerSync() {
        var recovery = new HealthRecovery();
        for (int i = 0; i < 100; i++) assertFalse(recovery.tick(20, 6, 20, 2));
        recovery.synchronizedHealth();
        assertFalse(recovery.tick(20, 6, 20, 2));
        assertTrue(recovery.tick(20, 6, 20, 2));
    }
    @Test void partialHealingInterruptsConsecutiveTicks() {
        var recovery = new HealthRecovery();
        recovery.synchronizedHealth();
        assertFalse(recovery.tick(20, 6, 20, 2));
        assertFalse(recovery.tick(19, 6, 20, 2));
        assertFalse(recovery.tick(20, 6, 20, 2));
        assertTrue(recovery.tick(20, 6, 20, 2));
        recovery.reset();
        assertFalse(recovery.armed());
        assertFalse(recovery.tick(20, 6, 20, 1));
    }
    @Test void invalidThresholdAndDeadPlayerDoNotArm() {
        var recovery = new HealthRecovery();
        recovery.synchronizedHealth();
        assertFalse(recovery.tick(20, 6, 6, 1));
        assertFalse(recovery.tick(0, 6, 20, 1));
        assertTrue(recovery.tick(20, 0, 20, 1));
    }
}

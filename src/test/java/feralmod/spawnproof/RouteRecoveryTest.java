package feralmod.spawnproof;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RouteRecoveryTest {
    @Test void calculationFailuresBackOffBeforeExhaustion() {
        var recovery = new RouteRecovery();
        for (int retry = 1; retry <= 3; retry++) {
            recovery.failure();
            assertTrue(recovery.waiting());
            assertFalse(recovery.exhausted());
            for (int i = 0; i < retry * 10; i++) recovery.tick(false, false);
            assertFalse(recovery.waiting());
        }
        recovery.failure();
        assertTrue(recovery.exhausted());
        recovery.reset();
        assertFalse(recovery.exhausted());
    }

    @Test void holdsDoNotCountAsStallsAndProgressResetsWatchdog() {
        var recovery = new RouteRecovery();
        for (int i = 0; i < 3000; i++) recovery.tick(true, false);
        assertFalse(recovery.waiting());
        for (int i = 0; i < 199; i++) recovery.tick(false, false);
        recovery.tick(false, true);
        for (int i = 0; i < 199; i++) recovery.tick(false, false);
        assertFalse(recovery.waiting());
        recovery.tick(false, false);
        assertTrue(recovery.waiting());
    }
}

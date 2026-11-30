package feralmod.spawnproof;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class Release110PolicyTest {
    @Test void confirmationWindowStartsAtInteractionNotRotationQueue() {
        PlacementAttempt a = new PlacementAttempt(0);
        assertFalse(a.expired(39)); assertFalse(a.invoked());
        a.interacted(30); assertFalse(a.expired(69)); assertTrue(a.expired(70));
        assertFalse(a.queueExpired(100));
    }
    @Test void unexecutedQueueCanExpireWithoutPretendingAnInteractionOccurred() {
        PlacementAttempt a = new PlacementAttempt(0);
        assertTrue(a.queueExpired(40)); assertFalse(a.invoked()); assertFalse(a.expired(100));
    }
    @Test void absentExecutorTriggersRecoveryButHeldOrArrivedRoutesDoNot() {
        IdleRouteWatch watch = new IdleRouteWatch();
        for (int i=0;i<19;i++) assertFalse(watch.tick(true,false,false,false,false));
        assertTrue(watch.tick(true,false,false,false,false));
        for (int i=0;i<100;i++) {
            assertFalse(watch.tick(true,false,false,true,false));
            assertFalse(watch.tick(true,false,false,false,true));
            assertFalse(watch.tick(true,true,false,false,false));
        }
    }
    @Test void continuousPlacementCannotStarveRetainedTravel() {
        PlacementSchedule s = new PlacementSchedule(); s.request(true,10,true);
        assertFalse(s.yieldToTravel(15,true)); assertTrue(s.yieldToTravel(16,true));
        assertFalse(s.yieldToTravel(16,false)); s.request(false,16,true);
        assertFalse(s.ready(23,16,true)); assertTrue(s.ready(24,16,true));
    }
}

package feralmod.spawnproof;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PlacementScheduleTest {
    @Test void cooldownDoesNotRequestMovementHold() {
        PlacementSchedule s = new PlacementSchedule();
        assertFalse(s.ready(3,4,true)); assertFalse(s.holding());
        assertTrue(s.ready(4,4,true));
    }
    @Test void handshakeIsRetainedUntilReleaseThenTravelHasEightTicks() {
        PlacementSchedule s = new PlacementSchedule();
        assertTrue(s.request(true,10,true));
        assertTrue(s.ready(11,10,true));
        assertFalse(s.request(true,11,true));
        assertTrue(s.request(false,12,true));
        assertFalse(s.ready(19,12,true));
        assertTrue(s.ready(20,12,true));
        assertTrue(s.ready(13,12,false));
    }
    @Test void manualModeKeepsConfiguredPacingAndResetClearsTravelInterval() {
        PlacementSchedule s = new PlacementSchedule();
        s.request(true,0,false); s.request(false,1,false);
        assertTrue(s.ready(2,2,false)); assertFalse(s.ready(1,2,false));
        s.request(true,2,true); s.request(false,3,true);
        assertFalse(s.ready(4,2,true)); s.reset(); assertTrue(s.ready(4,2,true));
    }
}

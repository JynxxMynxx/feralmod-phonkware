package feralmod.spawnproof;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CapPhaseTest {
    @Test void firstPauseCannotClickBeforePathInputsHaveBeenCleared() {
        CapPhase phase = new CapPhase();
        phase.queue();
        assertFalse(phase.paused(10, true));
        assertFalse(phase.paused(10, true));
        assertTrue(phase.paused(11, true));
        assertEquals(CapPhase.State.AIMING, phase.state());
        phase.clickRequested();
        assertTrue(phase.paused(12, true));
        phase.dispatched();
        assertEquals(CapPhase.State.WAITING_FOR_SERVER_CONFIRMATION, phase.state());
        phase.resume();
        assertEquals(CapPhase.State.RESUME_ROUTE, phase.state());
    }
    @Test void unsafeBoundaryRequiresANewCompletePause() {
        CapPhase phase = new CapPhase();
        phase.queue();
        assertFalse(phase.paused(1, true));
        assertFalse(phase.paused(2, false));
        assertFalse(phase.paused(3, true));
        assertTrue(phase.paused(4, true));
    }
}

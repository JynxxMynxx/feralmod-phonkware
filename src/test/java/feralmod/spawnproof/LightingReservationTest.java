package feralmod.spawnproof;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LightingReservationTest {
    @Test void pendingLightOnlyExcludesLocalNeighborhood() {
        assertTrue(LightingReservation.blocks(0));
        assertTrue(LightingReservation.blocks(225));
        assertFalse(LightingReservation.blocks(226));
    }
    @Test void settlementExpiresAtBoundary() {
        assertFalse(LightingReservation.settled(14,15));
        assertTrue(LightingReservation.settled(15,15));
        assertTrue(LightingReservation.settled(16,15));
    }
}

package feralmod.spawnproof;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LightingPolicyTest {
    @Test void targetEightUsesStrictBlockLightBoundary() {
        assertTrue(LightingPolicy.dark(true, 7, 8));
        assertFalse(LightingPolicy.dark(true, 8, 8));
        assertFalse(LightingPolicy.dark(true, 15, 8));
    }
    @Test void liquidOrOtherExcludedSurfaceNeverNeedsLighting() {
        assertFalse(LightingPolicy.dark(false, 0, 8));
    }
    @Test void spacingIsSoftAndZeroBeyondPreferredDistance() {
        assertEquals(0, LightingPolicy.spacingPenalty(100,10));
        assertEquals(0, LightingPolicy.spacingPenalty(200,10));
        assertEquals(75, LightingPolicy.spacingPenalty(25,10));
        assertTrue(Double.isFinite(LightingPolicy.spacingPenalty(0,10)));
    }
}

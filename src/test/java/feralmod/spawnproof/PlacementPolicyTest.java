package feralmod.spawnproof;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PlacementPolicyTest {
    @Test void exhaustedTargetsCannotReenterNearbyQueue() {
        assertTrue(PlacementPolicy.retryable(0));
        assertTrue(PlacementPolicy.retryable(2));
        assertFalse(PlacementPolicy.retryable(3));
        assertFalse(PlacementPolicy.retryable(4));
    }
    @Test void boundedPipelineHonorsCooldownWithoutSerializingAllConfirmations() {
        assertFalse(PlacementPolicy.canSchedule(9, 10, 0));
        assertTrue(PlacementPolicy.canSchedule(10, 10, 0));
        assertTrue(PlacementPolicy.canSchedule(10, 10, 1));
        assertFalse(PlacementPolicy.canSchedule(10, 10, 2));
    }
    @Test void nativeClickSpeedIsNeverBypassed() {
        assertEquals(4, PlacementPolicy.clickInterval(2, 4));
        assertEquals(8, PlacementPolicy.clickInterval(8, 4));
        assertEquals(1, PlacementPolicy.clickInterval(0, 0));
    }
}

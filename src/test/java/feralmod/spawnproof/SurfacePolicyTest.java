package feralmod.spawnproof;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SurfacePolicyTest {
    @Test void opaqueDryExposedSurfaceNeedsCapRegardlessOfLighting() {
        assertTrue(SurfacePolicy.needsCap(false,false,true,true,true));
    }
    @Test void liquidsTransparentFloorsAndExistingCapsAreSkipped() {
        assertFalse(SurfacePolicy.needsCap(true,false,true,true,true));
        assertFalse(SurfacePolicy.needsCap(false,true,true,true,true));
        assertFalse(SurfacePolicy.needsCap(false,false,false,true,true));
        assertFalse(SurfacePolicy.needsCap(false,false,true,false,true));
        assertFalse(SurfacePolicy.needsCap(false,false,true,true,false));
    }
    @Test void travelIsNotInterruptedButAcknowledgedEpisodesCanFinish() {
        assertFalse(SurfacePolicy.serviceNearby(true,false));
        assertTrue(SurfacePolicy.serviceNearby(true,true));
        assertTrue(SurfacePolicy.serviceNearby(false,false));
    }
}

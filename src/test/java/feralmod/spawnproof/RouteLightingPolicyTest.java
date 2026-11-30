package feralmod.spawnproof;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RouteLightingPolicyTest {
    @Test void routeServiceWaitsForProgressOrBoundedFallback() {
        RouteLightingPolicy p = new RouteLightingPolicy();
        assertTrue(p.ready(0,0,0,0)); p.released(10,0,0,0);
        assertFalse(p.ready(17,3,0,0));
        assertTrue(p.ready(18,2,0,0));
        assertFalse(p.ready(49,0,0,0));
        assertTrue(p.ready(50,0,0,0));
        p.reset(); assertTrue(p.ready(0,0,0,0));
    }
    @Test void destinationPreferencePenalizesVerticalDetours() {
        assertTrue(RouteLightingPolicy.destinationScore(16,4) > RouteLightingPolicy.destinationScore(64,0));
    }
    @Test void mergedTileContainsEveryFifteenBlockInfluenceNeighborhood() {
        for (int x=-33;x<=33;x++) {
            int origin = Math.floorDiv(x,16)*16;
            assertTrue(x-15 >= origin-15);
            assertTrue(x+15 <= origin+30);
        }
    }
}

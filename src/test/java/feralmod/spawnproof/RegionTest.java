package feralmod.spawnproof;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RegionTest {
    @Test void reversedNegativeCornersAndInclusiveFloor() {
        Region r = Region.between(3, 64, 2, -2, 64, -4);
        assertEquals(42, r.volume());
        assertTrue(r.contains(-2, 64, -4));
        assertTrue(r.contains(3, 64, 2));
        assertFalse(r.contains(3, 65, 2));
        assertFalse(r.contains(4, 64, 2));
    }

    @Test void largeVolumeDoesNotWrapToInt() {
        assertEquals(10_000_000_000L, Region.between(0, 0, 0, 99999, 0, 99999).volume());
        assertThrows(ArithmeticException.class, () -> Region.between(Integer.MIN_VALUE, Integer.MIN_VALUE,
            Integer.MIN_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE).volume());
    }
}

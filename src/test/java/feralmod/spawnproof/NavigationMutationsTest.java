package feralmod.spawnproof;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NavigationMutationsTest {
    @Test void requiresIntentAndServerChange() {
        var ledger = new NavigationMutations<String, String>(10);
        ledger.confirm("unrelated", "stone");
        assertTrue(ledger.drain(0).isEmpty());
        ledger.expect("step", "air", true, 0);
        ledger.confirm("step", "air");
        assertTrue(ledger.pending());
        assertTrue(ledger.drain(1).isEmpty());
        ledger.confirm("step", "stone");
        var change = ledger.drain(2).getFirst();
        assertEquals("air", change.before());
        assertEquals("stone", change.after());
        assertTrue(change.placement());
        assertFalse(ledger.pending());
    }

    @Test void repeatedIntentPreservesPrePredictionState() {
        var ledger = new NavigationMutations<String, String>(10);
        ledger.expect("step", "air", true, 0);
        ledger.expect("step", "predicted-stone", true, 1);
        ledger.confirm("step", "stone");
        assertEquals("air", ledger.drain(2).getFirst().before());
    }

    @Test void tracksBreaksAndSevenPillarBlocksIndependently() {
        var ledger = new NavigationMutations<Integer, String>(10);
        for (int y = 1; y <= 7; y++) {
            ledger.expect(y, "air", true, y);
            ledger.confirm(y, "stone");
        }
        assertEquals(7, ledger.drain(8).size());
        // World eligibility, not this intent history, discounts covered lower supports.
        ledger.expect(7, "stone", false, 9);
        ledger.confirm(7, "air");
        assertFalse(ledger.drain(10).getFirst().placement());
    }

    @Test void rejectionExpiresAndLimitsAreExplicit() {
        var ledger = new NavigationMutations<Integer, String>(1);
        ledger.expect(1, "air", true, 0);
        ledger.drain(40);
        assertFalse(ledger.pending());
        ledger.expect(2, "air", true, 41);
        ledger.expect(3, "air", true, 41);
        assertTrue(ledger.overflowed());
        ledger.clear();
        assertFalse(ledger.overflowed());
        assertFalse(ledger.pending());
    }
}

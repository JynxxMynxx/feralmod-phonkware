package feralmod.spawnproof;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CoverageLedgerTest {
    @Test void unknownPendingAndDeferredCannotBeComplete() {
        CoverageLedger c = new CoverageLedger(3);
        c.mark(0, CoverageLedger.State.CLEAR);
        c.mark(1, CoverageLedger.State.CONFIRMED);
        assertFalse(c.complete()); assertEquals(1, c.unchecked());
        c.mark(2, CoverageLedger.State.PENDING); assertFalse(c.complete());
        c.mark(2, CoverageLedger.State.DEFERRED); assertFalse(c.complete());
        c.mark(2, CoverageLedger.State.CONFIRMED); assertTrue(c.complete());
    }
    @Test void changesInvalidateProofAndAllowRescan() {
        CoverageLedger c = new CoverageLedger(1);
        c.mark(0, CoverageLedger.State.CLEAR); assertTrue(c.complete());
        c.invalidate(0); assertFalse(c.complete()); assertEquals(1, c.unchecked());
        c.mark(0, CoverageLedger.State.NEEDS_CAP); assertFalse(c.complete());
        c.mark(0, CoverageLedger.State.CONFIRMED); assertTrue(c.complete());
    }
    @Test void rejectsOutOfBoundsCells() {
        assertThrows(IndexOutOfBoundsException.class, () -> new CoverageLedger(1).mark(1, CoverageLedger.State.CLEAR));
    }
}

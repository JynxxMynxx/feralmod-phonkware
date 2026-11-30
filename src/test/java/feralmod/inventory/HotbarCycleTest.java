package feralmod.inventory;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class HotbarCycleTest {
    private List<Object> items() {
        List<Object> out = new ArrayList<>();
        for (int i = 0; i < 36; i++) out.add(i < 21 ? "item-" + i : null);
        return out;
    }
    private int[] initial() { int[] a = new int[36]; for (int i = 0; i < 36; i++) a[i] = i; return a; }
    private void apply(int[] a, List<HotbarCycle.Swap> swaps, boolean[] locks) {
        for (var swap : swaps) {
            assertTrue(swap.inventory() >= 9 && swap.inventory() < 36);
            assertFalse(locks[swap.hotbar()]);
            int t = a[swap.inventory()]; a[swap.inventory()] = a[swap.hotbar()]; a[swap.hotbar()] = t;
        }
    }
    @Test void lockedSixCyclesTwelveAndReversesExactly() {
        boolean[] locks = {true,true,true,true,true,true,false,false,false};
        HotbarCycle c = new HotbarCycle(items(), locks);
        assertEquals(5, c.size());
        int[] layout = initial();
        apply(layout, c.move(1), locks);
        assertArrayEquals(new int[]{0,1,2,3,4,5,9,10,11}, Arrays.copyOf(layout, 9));
        int[] pageOne = layout.clone();
        apply(layout, c.move(1), locks); apply(layout, c.move(-1), locks);
        assertArrayEquals(pageOne, layout);
        apply(layout, c.move(-1), locks); assertArrayEquals(initial(), layout);
    }
    @Test void allLocksAndNoUniqueCandidatesAreNoOps() {
        boolean[] locks = new boolean[9]; Arrays.fill(locks, true);
        assertTrue(new HotbarCycle(items(), locks).move(1).isEmpty());
        List<Object> duplicates = new ArrayList<>(Collections.nCopies(36, "same"));
        assertEquals(1, new HotbarCycle(duplicates, new boolean[9]).size());
    }
    @Test void partialPageAndReverseWrapPreserveAllTokens() {
        Random random = new Random(118);
        for (int run = 0; run < 300; run++) {
            boolean[] locks = new boolean[9]; for (int i = 0; i < 9; i++) locks[i] = random.nextBoolean();
            HotbarCycle c = new HotbarCycle(items(), locks);
            int[] state = initial();
            for (int i = 0; i < c.size(); i++) apply(state, c.move(-1), locks);
            assertArrayEquals(initial(), state);
            for (int i = 0; i < 20; i++) { int[] before = state.clone(); apply(state,c.move(1),locks); apply(state,c.move(-1),locks); assertArrayEquals(before,state); }
        }
    }
}

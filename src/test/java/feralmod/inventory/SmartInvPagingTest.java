package feralmod.inventory;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class SmartInvPagingTest {
    @Test void boundaryPagesReplaceOnlyUnlockedSlotsWithTypesAbsentFromInitialHotbar() {
        List<Object> items = new ArrayList<>(Collections.nCopies(36, null));
        for (int i=0;i<9;i++) items.set(i, "hotbar-"+i);
        items.set(9,"hotbar-0"); // Duplicate of a locked hotbar item must not enter a page.
        items.set(10,"new-A"); items.set(11,"new-A");
        items.set(12,"new-B"); items.set(13,"new-C");
        boolean[] locked = {true,true,true,true,true,true,true,false,false};
        var cycle = new HotbarCycle(items, locked);
        assertEquals(3, cycle.size());
        List<Object> state = new ArrayList<>(items);
        apply(state, cycle.move(1));
        assertEquals("new-A", state.get(7)); assertEquals("new-B", state.get(8));
        for(int i=0;i<7;i++) assertEquals(items.get(i),state.get(i));
        apply(state, cycle.move(1));
        assertEquals("new-C", state.get(7)); assertEquals("new-B", state.get(8));
        apply(state, cycle.move(-1));
        assertEquals("new-A", state.get(7)); assertEquals("new-B", state.get(8));
        apply(state, cycle.move(-1));
        assertEquals(items,state);
    }
    @Test void reverseFromInitialPageWrapsAndRestoresExactInventory() {
        List<Object> items = new ArrayList<>();
        for(int i=0;i<36;i++) items.add("type-"+i);
        boolean[] locked = new boolean[9]; locked[0]=locked[4]=locked[8]=true;
        var cycle = new HotbarCycle(items,locked);
        List<Object> state = new ArrayList<>(items);
        apply(state,cycle.move(-1));
        assertEquals(cycle.size()-1,cycle.page());
        for(int i : new int[]{0,4,8}) assertEquals(items.get(i),state.get(i));
        apply(state,cycle.move(1));
        assertEquals(items,state);
    }
    private static void apply(List<Object> state,List<HotbarCycle.Swap> swaps) {
        for(var swap:swaps) Collections.swap(state,swap.inventory(),swap.hotbar());
    }
}

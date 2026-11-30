package feralmod.network;

import org.junit.jupiter.api.Test;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;
import static feralmod.network.PacketBudget.Kind.*;
import static org.junit.jupiter.api.Assertions.*;

class PacketBudgetTest {
    @Test void exactRollingBoundaryAndNoReconfigureReset() {
        AtomicLong now = new AtomicLong(); PacketBudget b = new PacketBudget(now::get);
        b.configure(GLOBAL, 2, 4000);
        assertTrue(b.take(GLOBAL)); now.set(1); assertTrue(b.take(GLOBAL)); assertFalse(b.take(GLOBAL));
        b.configure(GLOBAL, 2, 4000); assertFalse(b.take(GLOBAL));
        now.set(3999); assertFalse(b.take(GLOBAL)); now.set(4000); assertTrue(b.take(GLOBAL)); assertFalse(b.take(GLOBAL));
        now.set(4001); assertTrue(b.take(GLOBAL));
    }
    @Test void independentCategoriesAndHeadroom() {
        PacketBudget b = new PacketBudget(() -> 0); b.configure(GLOBAL, 50, 4000); b.configure(CLICK, 2, 4200);
        assertTrue(b.available(GLOBAL,40)); for(int i=0;i<10;i++) b.take(GLOBAL);
        assertFalse(b.available(GLOBAL,40)); assertTrue(b.take(CLICK)); assertTrue(b.take(CLICK)); assertFalse(b.take(CLICK));
        assertEquals(10,b.used(GLOBAL));
    }
    @Test void concurrentCallsNeverOverspend() {
        PacketBudget b = new PacketBudget(() -> 0); b.configure(GLOBAL, 100,4000);
        assertEquals(100, IntStream.range(0,10000).parallel().filter(i -> b.take(GLOBAL)).count());
    }
}

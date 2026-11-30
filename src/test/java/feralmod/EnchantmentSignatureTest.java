package feralmod;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class EnchantmentSignatureTest {
    @Test void orderingDoesNotSplitGroups() {
        Map<String, Integer> forward = new LinkedHashMap<>();
        forward.put("minecraft:efficiency", 5); forward.put("minecraft:unbreaking", 3);
        Map<String, Integer> reverse = new LinkedHashMap<>();
        reverse.put("minecraft:unbreaking", 3); reverse.put("minecraft:efficiency", 5);
        var a = new EnchantmentSignature("minecraft:diamond_pickaxe", forward, Map.of());
        var b = new EnchantmentSignature("minecraft:diamond_pickaxe", reverse, Map.of());
        assertEquals(a, b);
        assertEquals(a.sortKey(), b.sortKey());
        forward.clear();
        assertEquals(2, a.applied().size());
    }

    @Test void typeLevelAndStorageRemainDistinct() {
        var base = new EnchantmentSignature("pickaxe", Map.of("efficiency", 5), Map.of());
        assertNotEquals(base, new EnchantmentSignature("axe", Map.of("efficiency", 5), Map.of()));
        assertNotEquals(base, new EnchantmentSignature("pickaxe", Map.of("efficiency", 4), Map.of()));
        assertNotEquals(base, new EnchantmentSignature("pickaxe", Map.of(), Map.of("efficiency", 5)));
    }
}

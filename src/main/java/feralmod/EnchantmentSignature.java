package feralmod;

import java.util.Map;
import java.util.TreeMap;

/** Stable grouping identity; display name and damage intentionally have no role. */
public record EnchantmentSignature(String item, Map<String, Integer> applied, Map<String, Integer> stored) {
    public EnchantmentSignature {
        applied = Map.copyOf(applied);
        stored = Map.copyOf(stored);
    }

    public String sortKey() {
        return item + ":applied=" + new TreeMap<>(applied) + ":stored=" + new TreeMap<>(stored);
    }
}

package feralmod.compat.settings;
import net.minecraft.block.Block;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import java.util.*;
import java.util.function.Predicate;
public final class BlockListSetting {
    public static final class Builder extends feralmod.compat.settings.Builder<List<Block>,Builder> {
        private Predicate<Block> filter = b -> true;
        public Builder() { value = List.of(); }
        public Builder defaultValue(Block... blocks) { value = List.of(blocks); return this; }
        public Builder filter(Predicate<Block> filter) { this.filter = filter; return this; }
        @Override public Setting<List<Block>> build() {
            var setting = super.build();
            setting.encode = blocks -> String.join(",", blocks.stream().map(b -> Registries.BLOCK.getId(b).toString()).toList());
            setting.decode = text -> {
                var result = new ArrayList<Block>();
                for (String id : text.split(",")) {
                    if (id.isBlank()) continue;
                    Identifier key = Identifier.tryParse(id.trim());
                    if (key == null || !Registries.BLOCK.containsId(key)) throw new IllegalArgumentException("Unknown block: " + id);
                    Block block = Registries.BLOCK.get(key);
                    if (!filter.test(block)) throw new IllegalArgumentException("Unsupported block for " + name + ": " + id);
                    if (!result.contains(block)) result.add(block);
                }
                return List.copyOf(result);
            };
            return setting;
        }
    }
}

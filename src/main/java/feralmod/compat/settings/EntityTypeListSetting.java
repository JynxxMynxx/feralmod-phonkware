package feralmod.compat.settings;
import net.minecraft.entity.EntityType;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import java.util.*;
public final class EntityTypeListSetting {
    public static final class Builder extends feralmod.compat.settings.Builder<Set<EntityType<?>>,Builder> {
        public Builder() { value = Set.of(); }
        public Builder defaultValue(EntityType<?>... types) { value = Set.of(types); return this; }
        @Override public Setting<Set<EntityType<?>>> build() {
            var setting = super.build();
            setting.encode = types -> String.join(",", types.stream().map(t -> Registries.ENTITY_TYPE.getId(t).toString()).sorted().toList());
            setting.decode = text -> {
                Set<EntityType<?>> result = new LinkedHashSet<>();
                for (String id : text.split(",")) {
                    if (id.isBlank()) continue;
                    Identifier key = Identifier.tryParse(id.trim());
                    if (key == null || !Registries.ENTITY_TYPE.containsId(key)) throw new IllegalArgumentException("Unknown entity: " + id);
                    result.add(Registries.ENTITY_TYPE.get(key));
                }
                return Set.copyOf(result);
            };
            return setting;
        }
    }
}

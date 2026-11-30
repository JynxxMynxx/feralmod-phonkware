package feralmod.compat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.decoration.EndCrystalEntity;
/** Conservative estimates; deliberately do not claim exact combat simulation. */
public final class Threats {
    public static float attackDamage(PlayerEntity player) {
        // Include the stack's attack modifier via the live attribute and an airborne critical allowance.
        int sharpness = dev.phonk.util.EnchantmentUtil.getLevel(net.minecraft.enchantment.Enchantments.SHARPNESS, player.getMainHandStack());
        double enchantment = sharpness == 0 ? 0 : .5 * sharpness + .5;
        return (float)Math.max(0, player.getAttributeValue(EntityAttributes.ATTACK_DAMAGE) * 1.5 + enchantment);
    }
    public static float possibleHealthReductions() {
        var mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null) return 0;
        float damage = mc.player.isTouchingWater() ? 0 : (float)Math.max(0, mc.player.fallDistance - 3);
        for (var entity : mc.world.getEntities()) {
            if (entity instanceof EndCrystalEntity) damage = Math.max(damage, dev.phonk.util.DamageUtil.crystalMaxSelfDamage(entity.getEntityPos()));
            else if (entity instanceof PlayerEntity other && other != mc.player && mc.player.distanceTo(other) <= 5
                && !dev.phonk.Phonk.friendManager.isFriend(other.getName().getString())) damage = Math.max(damage, attackDamage(other));
        }
        return damage;
    }
}

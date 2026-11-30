package feralmod.mixin;

import feralmod.modules.AdvancedSpawnProofer;
import feralmod.compat.Modules;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Captures state before client prediction using Minecraft methods, not Baritone internals. */
@Mixin(ClientPlayerInteractionManager.class)
public abstract class ClientPlayerInteractionManagerMixin {
    @Inject(method = "interactBlock", at = @At("HEAD"))
    private void feralmod$placementIntent(ClientPlayerEntity player, Hand hand, BlockHitResult hit,
                                         CallbackInfoReturnable<ActionResult> cir) {
        if (!(player.getStackInHand(hand).getItem() instanceof BlockItem)) return;
        var context = new ItemPlacementContext(player, hand, player.getStackInHand(hand), hit);
        notifyModule(context.getBlockPos(), true);
    }

    @Inject(method = {"attackBlock", "updateBlockBreakingProgress"}, at = @At("HEAD"))
    private void feralmod$breakIntent(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir) {
        notifyModule(pos, false);
    }

    private static void notifyModule(BlockPos pos, boolean placement) {
        Modules modules = Modules.get();
        if (modules == null) return;
        AdvancedSpawnProofer module = modules.get(AdvancedSpawnProofer.class);
        if (module != null && module.isActive()) module.onNavigationInteraction(pos, placement);
    }
}

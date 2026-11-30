package feralmod.mixin;

import feralmod.modules.UnfocusedInputGuard;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(GameRenderer.class)
public abstract class FocusPauseMixin {
    @Redirect(method = "render", at = @At(value = "FIELD", target = "Lnet/minecraft/client/option/GameOptions;pauseOnLostFocus:Z"))
    private boolean feralmod$pauseOption(GameOptions options) {
        return !UnfocusedInputGuard.enabled() && options.pauseOnLostFocus;
    }
}

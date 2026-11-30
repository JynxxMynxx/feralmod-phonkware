package feralmod.mixin;

import feralmod.modules.UnfocusedInputGuard;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftClient.class)
public abstract class FocusMixin {
    @Inject(method = "onWindowFocusChanged", at = @At("TAIL"))
    private void feralmod$focus(boolean focused, CallbackInfo ci) {
        var guard = UnfocusedInputGuard.get();
        if (guard != null) guard.focusChanged(focused);
    }
}

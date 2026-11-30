package feralmod.mixin;

import feralmod.modules.UnfocusedInputGuard;
import net.minecraft.client.Keyboard;
import net.minecraft.client.input.KeyInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Keyboard.class)
public abstract class FocusKeyboardMixin {
    @Inject(method = "onKey", at = @At("HEAD"), cancellable = true)
    private void feralmod$key(long window, int action, KeyInput input, CallbackInfo ci) {
        // Repeats from a key held across focus loss must not resurrect movement.
        if (UnfocusedInputGuard.enabled() && net.minecraft.client.MinecraftClient.getInstance().currentScreen == null && action == 2) {
            ci.cancel(); return;
        }
        if (UnfocusedInputGuard.blocked()) ci.cancel();
    }
}

package feralmod.mixin;

import feralmod.modules.UnfocusedInputGuard;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import net.minecraft.client.input.MouseInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mouse.class)
public abstract class FocusMouseMixin {
    @Shadow private double cursorDeltaX;
    @Shadow private double cursorDeltaY;
    @Inject(method = "onMouseButton", at = @At("HEAD"), cancellable = true)
    private void feralmod$click(long window, MouseInput input, int action, CallbackInfo ci) {
        if (!UnfocusedInputGuard.blocked()) return;
        var mc = MinecraftClient.getInstance();
        if (action == 1 && mc.isWindowFocused()) {
            UnfocusedInputGuard.get().rearm();
            mc.mouse.lockCursor();
            net.minecraft.client.option.KeyBinding.unpressAll();
            cursorDeltaX = cursorDeltaY = 0;
        }
        ci.cancel();
    }
    @Inject(method = "onMouseScroll", at = @At("HEAD"), cancellable = true)
    private void feralmod$scroll(long window, double horizontal, double vertical, CallbackInfo ci) {
        if (UnfocusedInputGuard.blocked()) ci.cancel();
    }
    @Inject(method = "updateMouse", at = @At("HEAD"), cancellable = true)
    private void feralmod$look(double delta, CallbackInfo ci) {
        if (UnfocusedInputGuard.blocked()) { cursorDeltaX = cursorDeltaY = 0; ci.cancel(); }
    }
}

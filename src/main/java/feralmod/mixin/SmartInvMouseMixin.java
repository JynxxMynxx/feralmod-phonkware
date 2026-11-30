package feralmod.mixin;

import feralmod.modules.SmartInv;
import net.minecraft.client.Mouse;
import net.minecraft.client.input.Scroller;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Mouse.class)
public abstract class SmartInvMouseMixin {
    @Redirect(method = "onMouseScroll", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/input/Scroller;scrollCycling(DII)I"))
    private int feralmod$cycle(double amount, int selected, int size) {
        SmartInv.scrolled(amount, selected, size);
        return Scroller.scrollCycling(amount, selected, size);
    }
}

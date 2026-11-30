package feralmod.mixin;
import feralmod.compat.Modules;
import feralmod.modules.ShulkerEview;
import net.minecraft.client.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(Mouse.class)
public abstract class TooltipScrollMixin {
    @Inject(method="onMouseScroll", at=@At("HEAD"), cancellable=true)
    private void feralmod$scroll(long window, double horizontal, double vertical, CallbackInfo ci) {
        var module = Modules.get().get(ShulkerEview.class);
        if (module != null && module.isActive() && module.scroll(vertical)) ci.cancel();
    }
}

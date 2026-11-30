package feralmod.mixin;
import feralmod.compat.Modules;
import feralmod.modules.ShulkerEview;
import feralmod.modules.ShulkerEviewTooltipComponent;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.screen.slot.Slot;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(HandledScreen.class)
public abstract class ContainerTooltipMixin {
    @Shadow protected Slot focusedSlot;
    @Inject(method="render", at=@At("TAIL"))
    private void feralmod$summary(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        var module = Modules.get().get(ShulkerEview.class);
        if (module == null || !module.isActive() || focusedSlot == null) return;
        var data = module.decorate(focusedSlot.getStack(), null);
        if (!(data instanceof ShulkerEviewTooltipComponent panel)) return;
        var mc = net.minecraft.client.MinecraftClient.getInstance();
        int width = panel.getWidth(mc.textRenderer), height = panel.getHeight(mc.textRenderer);
        int x = Math.max(0, Math.min(mouseX-width-12, mc.getWindow().getScaledWidth()-width));
        int y = Math.max(0, Math.min(mouseY, mc.getWindow().getScaledHeight()-height));
        panel.drawItems(mc.textRenderer, x, y, width, height, context);
    }
}

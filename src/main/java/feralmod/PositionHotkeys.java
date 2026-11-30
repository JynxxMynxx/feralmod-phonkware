package feralmod;
import dev.phonk.event.impl.input.KeyInputEvent;
import dev.phonk.event.impl.input.MouseInputEvent;
import dev.phonk.event.system.Subscribe;
import feralmod.compat.Modules;
import feralmod.modules.*;
import net.minecraft.client.MinecraftClient;
public final class PositionHotkeys {
    private void capture(int input) {
        var mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null || mc.currentScreen != null || !mc.isWindowFocused()
            || !mc.mouse.isCursorLocked() || UnfocusedInputGuard.blocked()) return;
        var module = Modules.get().get(AdvancedSpawnProofer.class);
        if (module.setPos1.get().matches(input)) module.captureCorner(true);
        if (module.setPos2.get().matches(input)) module.captureCorner(false);
    }
    @Subscribe(priority = Integer.MIN_VALUE) private void key(KeyInputEvent e) { if (!e.isCancelled() && e.getAction() == 1) capture(e.getKey()); }
    @Subscribe(priority = Integer.MIN_VALUE) private void mouse(MouseInputEvent e) { if (!e.isCancelled() && e.getAction() == 1) capture(-e.getButton()-2); }
}

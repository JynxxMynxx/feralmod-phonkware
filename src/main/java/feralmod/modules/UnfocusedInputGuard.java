package feralmod.modules;

import feralmod.Feralmod;
import feralmod.compat.Module;
import feralmod.compat.Modules;
import net.minecraft.client.option.KeyBinding;

/** Opt-in focus behavior; never changes vanilla options or Baritone forced inputs. */
public final class UnfocusedInputGuard extends Module {
    private final feralmod.FocusState focus = new feralmod.FocusState();

    public UnfocusedInputGuard() {
        super(Feralmod.CATEGORY, "unfocused-input-guard", "Prevents focus-loss pause and waits for a click before accepting gameplay input.");
        runInMainMenu = true;
    }
    public static UnfocusedInputGuard get() {
        return Modules.get() == null ? null : Modules.get().get(UnfocusedInputGuard.class);
    }
    public static boolean enabled() { var g = get(); return g != null && g.isActive(); }
    public static boolean blocked() {
        var g = get();
        return g != null && g.isActive() && g.mc.currentScreen == null
            && g.focus.blocked(g.mc.isWindowFocused());
    }
    @Override public void onActivate() { focus.enable(mc.isWindowFocused()); }
    @Override public void onDeactivate() { focus.reset(); }
    public void focusChanged(boolean focused) {
        if (!isActive() || focused) return;
        focus.lostFocus();
        KeyBinding.unpressAll();
        if (mc.mouse != null) mc.mouse.unlockCursor();
    }
    public void rearm() {
        if (mc.isWindowFocused()) { focus.click(true); KeyBinding.unpressAll(); }
    }
    @Override public String getInfoString() { return focus.awaitingClick() ? "Awaiting click" : "Ready"; }
}

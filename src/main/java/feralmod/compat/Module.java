package feralmod.compat;

import com.google.gson.*;
import feralmod.compat.settings.Settings;
import net.minecraft.client.MinecraftClient;

/** Private adaptation layer; modules remain native Phonkware modules. */
public class Module extends dev.phonk.features.modules.Module {
    protected static final MinecraftClient mc = MinecraftClient.getInstance();
    protected final Settings settings = new Settings(this);
    protected boolean runInMainMenu;
    public Module(Category category, String name, String description) { super(name, description, category); }
    public boolean isActive() { return isEnabled(); }
    public void onActivate() {}
    public void onDeactivate() {}
    @Override public void onEnable() {
        if (dev.phonk.pingbypass.PingBypassModules.isViewer()
            && !(this instanceof feralmod.modules.ShulkerEview) && !(this instanceof feralmod.modules.UnfocusedInputGuard)) {
            warning("This module is not supported in PingBypass viewer mode.");
            disable(); return;
        }
        onActivate();
    }
    @Override public void onDisable() { onDeactivate(); }
    public String getInfoString() { return null; }
    @Override public String getDisplayInfo() { return getInfoString(); }
    protected void info(String message, Object... args) { dev.phonk.features.commands.Command.sendMessage("[Feralmod] " + String.format(message, args)); }
    protected void warning(String message, Object... args) { info(message, args); }
    protected void error(String message, Object... args) { info(message, args); }
    @Override public JsonElement toJson() {
        JsonObject json = super.toJson().getAsJsonObject();
        settings.write(json);
        return json;
    }
    @Override public void fromJson(JsonElement element) {
        if (element == null || !element.isJsonObject()) return;
        JsonObject json = element.getAsJsonObject().deepCopy();
        boolean active = json.has("Enabled") && Boolean.parseBoolean(json.remove("Enabled").getAsString());
        if (isToggled()) disable();
        settings.read(json);
        settings.removeCustom(json);
        super.fromJson(json);
        if (active) enable();
    }
}

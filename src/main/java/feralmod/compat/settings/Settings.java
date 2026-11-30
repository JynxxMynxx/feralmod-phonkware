package feralmod.compat.settings;
import com.google.gson.JsonObject;
import feralmod.compat.Keybind;
import java.util.*;
public final class Settings {
    private final dev.phonk.features.modules.Module module;
    private final Map<String,SettingGroup> groups = new LinkedHashMap<>();
    private final List<Setting<?>> all = new ArrayList<>();
    public Settings(dev.phonk.features.modules.Module module) { this.module = module; }
    public SettingGroup getDefaultGroup() { return getGroup(""); }
    public SettingGroup createGroup(String name) { return getGroup(name); }
    public SettingGroup getGroup(String name) { return groups.computeIfAbsent(name, n -> new SettingGroup(this,n)); }
    void add(Setting setting, String page) {
        Object value = setting.get();
        if (value instanceof Keybind) {
            setting.encode = v -> Integer.toString(((Keybind)v).key());
            setting.decode = v -> new Keybind(Integer.parseInt((String)v));
        }
        Object stored = setting.encode == null ? value : setting.encode.apply(value);
        var nativeSetting = setting.min == null ? new dev.phonk.features.settings.Setting(setting.name, stored, setting.description)
            : new dev.phonk.features.settings.Setting(setting.name, stored, setting.min, setting.max, setting.description);
        nativeSetting.setPage(page);
        setting.nativeSetting = module.register(nativeSetting);
        all.add(setting);
    }
    public void write(JsonObject json) { /* native settings serialize the editable representation */ }
    public void read(JsonObject json) {
        for (Setting setting : all) if (setting.decode != null && json.has(setting.name)) {
            try {
                Object parsed = setting.decode.apply(json.get(setting.name).getAsString());
                setting.set(parsed);
            } catch (IllegalArgumentException invalid) {
                dev.phonk.Phonk.LOGGER.warn("Invalid Feralmod setting {}: {}", setting.name, invalid.getMessage());
            }
        }
    }
    public void removeCustom(JsonObject json) { for (Setting<?> setting : all) if (setting.decode != null) json.remove(setting.name); }
}

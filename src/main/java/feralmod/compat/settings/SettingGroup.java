package feralmod.compat.settings;
public final class SettingGroup {
    private final Settings settings;
    private final String page;
    SettingGroup(Settings settings, String page) { this.settings = settings; this.page = page; }
    public <T> Setting<T> add(Setting<T> setting) { settings.add(setting, page); return setting; }
}

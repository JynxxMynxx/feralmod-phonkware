package feralmod.compat;

public final class Modules {
    private static final Modules INSTANCE = new Modules();
    public static Modules get() { return INSTANCE; }
    public <T extends dev.phonk.features.modules.Module> T get(Class<T> type) {
        return dev.phonk.Phonk.moduleManager.getModuleByClass(type);
    }
}

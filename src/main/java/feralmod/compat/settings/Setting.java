package feralmod.compat.settings;

public final class Setting<T> {
    public final String name, description;
    private T value;
    final T min, max;
    dev.phonk.features.settings.Setting<?> nativeSetting;
    java.util.function.Function<T, String> encode;
    java.util.function.Function<String, T> decode;
    Setting(String name, String description, T value, T min, T max) {
        this.name = name; this.description = description; this.value = value; this.min = min; this.max = max;
    }
    public T get() {
        if (nativeSetting == null) return value;
        if (decode != null) {
            try { value = decode.apply((String) nativeSetting.getValue()); }
            catch (IllegalArgumentException invalid) {
                ((dev.phonk.features.settings.Setting)nativeSetting).setValue(encode.apply(value));
                dev.phonk.features.commands.Command.sendMessage("[Feralmod] Invalid " + name + ": " + invalid.getMessage());
            }
            return value;
        }
        return (T) nativeSetting.getValue();
    }
    public void set(T next) {
        value = next;
        if (nativeSetting != null) ((dev.phonk.features.settings.Setting) nativeSetting).setValue(encode == null ? next : encode.apply(next));
    }
}

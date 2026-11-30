package feralmod.compat.settings;

public abstract class Builder<T, B extends Builder<T,B>> {
    protected String name, description = "";
    protected T value, min, max;
    protected B self() { return (B) this; }
    public B name(String name) { this.name = name; return self(); }
    public B description(String description) { this.description = description; return self(); }
    public B defaultValue(T value) { this.value = value; return self(); }
    public B range(T min, T max) { this.min = min; this.max = max; return self(); }
    public B noSlider() { return self(); }
    public Setting<T> build() { return new Setting<>(name, description, value, min, max); }
}

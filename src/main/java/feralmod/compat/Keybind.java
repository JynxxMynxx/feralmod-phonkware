package feralmod.compat;
public final class Keybind {
    private final int key;
    public Keybind(int key) { this.key = key; }
    public int key() { return key; }
    public boolean matches(int input) { return key != -1 && key == input; }
    @Override public String toString() { return Integer.toString(key); }
}

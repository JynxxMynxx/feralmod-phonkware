package feralmod.spawnproof;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Restore only if the value is still ours; never overwrite a subsequent user/mod edit. */
public final class TemporaryOverride<T> implements AutoCloseable {
    private final Supplier<T> read;
    private final Consumer<T> write;
    private final T before, applied;
    public TemporaryOverride(Supplier<T> read, Consumer<T> write, T applied) {
        this.read = read; this.write = write; before = read.get(); this.applied = applied; write.accept(applied);
    }
    @Override public void close() { if (Objects.equals(read.get(), applied)) write.accept(before); }
}

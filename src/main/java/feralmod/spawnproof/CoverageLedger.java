package feralmod.spawnproof;

import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;

/** Compact full-volume scan proof. Unknown/unloaded cells never become checked. */
public final class CoverageLedger {
    public enum State { CLEAR, NEEDS_CAP, PENDING, CONFIRMED, DEFERRED, INVALIDATED }
    private final BitSet checked;
    private final Map<Integer, State> work = new HashMap<>();
    private final int volume;
    public CoverageLedger(int volume) { this.volume = volume; checked = new BitSet(volume); }
    public void mark(int index, State state) {
        if (index < 0 || index >= volume) throw new IndexOutOfBoundsException(index);
        if (state == State.INVALIDATED) checked.clear(index); else checked.set(index);
        if (state == State.CLEAR) work.remove(index); else work.put(index, state);
    }
    public void invalidate(int index) { checked.clear(index); work.remove(index); }
    public boolean checked(int index) { return checked.get(index); }
    public int unchecked() { return volume - checked.cardinality(); }
    public long count(State state) { return work.values().stream().filter(s -> s == state).count(); }
    public boolean complete() { return unchecked() == 0 && work.values().stream().allMatch(s -> s == State.CONFIRMED); }
    public String summary() { return "unchecked=" + unchecked() + ", needsCap=" + count(State.NEEDS_CAP)
        + ", pending=" + count(State.PENDING) + ", confirmed=" + count(State.CONFIRMED) + ", deferred=" + count(State.DEFERRED); }
}

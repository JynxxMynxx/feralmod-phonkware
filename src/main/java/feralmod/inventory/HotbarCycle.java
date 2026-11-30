package feralmod.inventory;

import java.util.*;

/** Pure permutation planner. Tokens identify actual stacks, not just item types. */
public final class HotbarCycle {
    public record Swap(int inventory, int hotbar) {}
    private final List<int[]> pages = new ArrayList<>();
    private final boolean[] locked;
    private int page;

    public HotbarCycle(List<?> identities, boolean[] locked) {
        if (identities.size() != 36 || locked.length != 9) throw new IllegalArgumentException();
        this.locked = locked.clone();
        int[] layout = new int[36];
        for (int i = 0; i < 36; i++) layout[i] = i;
        pages.add(layout.clone());
        List<Integer> free = new ArrayList<>();
        Set<Object> seen = new HashSet<>();
        for (int h = 0; h < 9; h++) {
            if (!locked[h]) free.add(h);
            if (identities.get(h) != null) seen.add(identities.get(h));
        }
        if (free.isEmpty()) return;
        List<Integer> candidates = new ArrayList<>();
        for (int i = 9; i < 36; i++) {
            Object key = identities.get(i);
            if (key != null && seen.add(key)) candidates.add(i);
        }
        for (int start = 0; start < candidates.size(); start += free.size()) {
            for (int j = 0; j < free.size() && start + j < candidates.size(); j++) {
                int h = free.get(j), token = candidates.get(start + j), source = index(layout, token);
                exchange(layout, source, h);
            }
            pages.add(layout.clone());
        }
    }
    public int page() { return page; }
    public int size() { return pages.size(); }
    public List<Swap> move(int direction) {
        int next = Math.floorMod(page + Integer.signum(direction), pages.size());
        List<Swap> swaps = transform(pages.get(page), pages.get(next), locked);
        page = next;
        return swaps;
    }
    private static int index(int[] a, int token) {
        for (int i = 0; i < a.length; i++) if (a[i] == token) return i;
        throw new IllegalArgumentException("Missing token");
    }
    private static void exchange(int[] a, int x, int y) { int t = a[x]; a[x] = a[y]; a[y] = t; }
    /** Restore the entire permutation, including inventory order, using only legal SWAP clicks. */
    static List<Swap> transform(int[] from, int[] target, boolean[] locked) {
        int[] state = from.clone();
        List<Swap> out = new ArrayList<>();
        int hub = -1;
        for (int h = 0; h < 9; h++) if (!locked[h]) { hub = h; break; }
        if (hub < 0) return out;
        for (int slot = 0; slot < 36; slot++) {
            if (slot < 9 && locked[slot]) continue;
            if (state[slot] == target[slot]) continue;
            int source = index(state, target[slot]);
            if (slot >= 9 && source < 9) apply(state, out, slot, source);
            else if (slot < 9 && source >= 9) apply(state, out, source, slot);
            else if (slot >= 9) {
                apply(state, out, slot, hub); apply(state, out, source, hub); apply(state, out, slot, hub);
            } else {
                apply(state, out, 9, slot); apply(state, out, 9, source); apply(state, out, 9, slot);
            }
        }
        if (!Arrays.equals(state, target)) throw new IllegalStateException("Invalid permutation plan");
        return List.copyOf(out);
    }
    private static void apply(int[] state, List<Swap> out, int inventory, int hotbar) {
        exchange(state, inventory, hotbar); out.add(new Swap(inventory, hotbar));
    }
}

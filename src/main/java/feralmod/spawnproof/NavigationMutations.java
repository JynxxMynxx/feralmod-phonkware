package feralmod.spawnproof;

import java.util.*;

/** Bounded, thread-safe interaction-intent ledger; confirmation never trusts client prediction. */
public final class NavigationMutations<K, S> {
    public record Change<K, S>(K position, S before, S after, boolean placement) {}
    private record Intent<S>(S before, boolean placement, long deadline) {}
    private final Map<K, Intent<S>> intents = new HashMap<>();
    private final List<Change<K, S>> confirmed = new ArrayList<>();
    private final int capacity;
    private boolean overflow;

    public NavigationMutations(int capacity) { this.capacity = capacity; }

    public synchronized void expect(K pos, S before, boolean placement, long now) {
        if (!intents.containsKey(pos) && intents.size() >= capacity) { overflow = true; return; }
        // Preserve the pre-prediction state across repeated interactions.
        Intent<S> old = intents.get(pos);
        // Repeated attempts must not extend a rejected intent forever.
        intents.put(pos, new Intent<>(old == null ? before : old.before(), placement || old != null && old.placement(), old == null ? now + 40 : old.deadline()));
    }

    public synchronized void confirm(K pos, S after) {
        Intent<S> intent = intents.get(pos);
        if (intent == null || Objects.equals(intent.before(), after)) return;
        if (confirmed.size() >= capacity) { overflow = true; return; }
        intents.remove(pos);
        confirmed.add(new Change<>(pos, intent.before(), after, intent.placement()));
    }

    public synchronized List<Change<K, S>> drain(long now) {
        intents.values().removeIf(i -> i.deadline() <= now);
        List<Change<K, S>> result = List.copyOf(confirmed);
        confirmed.clear();
        return result;
    }

    public synchronized boolean pending() { return !intents.isEmpty() || !confirmed.isEmpty(); }
    public synchronized boolean overflowed() { return overflow; }
    public synchronized void clear() { intents.clear(); confirmed.clear(); overflow = false; }
}

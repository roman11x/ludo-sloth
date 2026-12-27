package Model.game;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Keeps a game's listeners and delivers its events to them (Observer pattern).
 * <p>
 * If a listener calls back into {@link Game} while it is being notified, the new events are queued
 * and delivered after the current ones. This keeps the events in order for every listener, and a
 * long chain of automatic replies doesn't grow the call stack.
 */
final class GameEvents {
    private record Batch(List<Consumer<GameListener>> events, List<GameListener> recipients) { }

    private final List<GameListener> listeners = new ArrayList<>();
    private final Deque<Batch> queue = new ArrayDeque<>();
    private boolean delivering;

    /** Adding a listener twice has no effect. */
    void add(GameListener listener) {
        Objects.requireNonNull(listener, "listener");
        if (!listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    /** Does nothing if the listener was not added. */
    void remove(GameListener listener) {
        listeners.remove(listener);
    }

    /**
     * Delivers each event to every listener in the order they were added. The listeners are those
     * registered now, even if one is added or removed during delivery. If a listener throws, the
     * remaining events are dropped and the exception reaches the caller.
     */
    void publish(List<Consumer<GameListener>> events) {
        queue.addLast(new Batch(List.copyOf(events), List.copyOf(listeners)));
        if (delivering) return;
        delivering = true;
        try {
            while (!queue.isEmpty()) {
                Batch batch = queue.removeFirst();
                for (Consumer<GameListener> event : batch.events()) {
                    for (GameListener listener : batch.recipients()) event.accept(listener);
                }
            }
        } finally {
            delivering = false;
            queue.clear();
        }
    }
}

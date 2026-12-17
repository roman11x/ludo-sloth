package Controller;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Runs board movement animations and the game notifications that follow them one at a time, in
 * arrival order (PER-003). Each queued step receives a completion callback and calls it once done
 * (immediately for synchronous updates, or when the 200 ms-per-square animation finishes).
 */
final class MoveStepQueue {

    private final Deque<Consumer<Runnable>> pending = new ArrayDeque<>();
    private boolean active;
    private boolean stopped;

    /** Enqueues {@code step}; starts it at once if no earlier step is still running. */
    void enqueue(Consumer<Runnable> step) {
        Objects.requireNonNull(step, "step");
        if (stopped) {
            return;
        }
        pending.addLast(step);
        if (!active) {
            drain();
        }
    }

    /** True while an asynchronous step (such as a piece movement animation) is in flight. */
    boolean isRunning() {
        return active;
    }

    /** Clears pending follow-up steps and ignores late callbacks, e.g. when leaving to Main Menu. */
    void stop() {
        stopped = true;
        pending.clear();
        active = false;
    }

    private void drain() {
        while (!stopped && !pending.isEmpty()) {
            active = true;
            Consumer<Runnable> step = pending.removeFirst();
            boolean[] completed = {false};
            boolean[] finishedInline = {false};
            boolean[] returned = {false};
            step.accept(() -> {
                if (stopped || completed[0]) {
                    return;
                }
                completed[0] = true;
                if (!returned[0]) {
                    finishedInline[0] = true;
                } else {
                    drain();
                }
            });
            returned[0] = true;
            if (!finishedInline[0]) {
                return;
            }
        }
        active = false;
    }
}

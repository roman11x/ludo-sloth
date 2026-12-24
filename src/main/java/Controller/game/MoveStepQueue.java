package Controller.game;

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
    private boolean paused;
    private boolean stopped;

    /** Enqueues {@code step}; starts it at once if the queue is not paused and no step is running. */
    void enqueue(Consumer<Runnable> step) {
        Objects.requireNonNull(step, "step");
        if (stopped) {
            return;
        }
        pending.addLast(step);
        if (!active && !paused) {
            drain();
        }
    }

    /**
     * True while an asynchronous step (such as a piece movement animation) is in flight, or while
     * queued steps are waiting behind a pause.
     */
    boolean isRunning() {
        return !stopped && (active || (paused && !pending.isEmpty()));
    }

    /**
     * Pauses starting further queued steps while a modal confirmation dialog is open.
     *
     * @return {@code true} if this call paused the queue
     */
    boolean pause() {
        if (stopped || paused) {
            return false;
        }
        paused = true;
        return true;
    }

    /** Resumes draining queued steps if paused and no step is currently in flight. */
    void resume() {
        if (stopped || !paused) {
            return;
        }
        paused = false;
        if (!active && !pending.isEmpty()) {
            drain();
        }
    }

    /** Clears pending follow-up steps and ignores late callbacks, e.g. when leaving to Main Menu. */
    void stop() {
        stopped = true;
        paused = false;
        pending.clear();
        active = false;
    }

    private void drain() {
        while (!stopped && !paused && !pending.isEmpty()) {
            active = true;
            Consumer<Runnable> step = pending.removeFirst();
            boolean[] completed = {false};
            boolean[] finishedInline = {false};
            boolean[] returned = {false};
            try {
                step.accept(() -> {
                    if (stopped || completed[0]) {
                        return;
                    }
                    completed[0] = true;
                    if (!returned[0]) {
                        finishedInline[0] = true;
                    } else {
                        active = false;
                        if (!paused) {
                            drain();
                        }
                    }
                });
            } catch (Throwable failure) {
                completed[0] = true;
                active = false;
                if (!stopped && !paused && !pending.isEmpty()) {
                    try {
                        drain();
                    } catch (Throwable suppressed) {
                        failure.addSuppressed(suppressed);
                    }
                }
                throw failure;
            }
            returned[0] = true;
            if (!finishedInline[0]) {
                return;
            }
        }
        active = false;
    }
}

package Model.game;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.function.LongSupplier;

/** Times one game: it starts when created and keeps its final duration once stopped. */
final class GameClock {
    private final LocalDateTime startTime;
    private final LongSupplier nanoTime;
    private final long startedAtNanos;
    private Duration finalDuration;

    /**
     * @param clock gives the start time; it is not used to measure the elapsed time
     * @param nanoTime measures the elapsed time; must never go backwards
     */
    GameClock(Clock clock, LongSupplier nanoTime) {
        this.startTime = LocalDateTime.now(clock);
        this.nanoTime = nanoTime;
        this.startedAtNanos = nanoTime.getAsLong();
    }

    LocalDateTime startTime() {
        return startTime;
    }

    /** The time since the start, or the final duration once stopped. */
    Duration duration() {
        // Subtract nanoTime readings: their absolute values are not timestamps.
        return finalDuration == null ? Duration.ofNanos(nanoTime.getAsLong() - startedAtNanos) : finalDuration;
    }

    void stop() {
        finalDuration = duration();
    }
}

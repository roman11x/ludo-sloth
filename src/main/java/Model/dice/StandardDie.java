package Model.dice;

import java.util.Objects;
import java.util.Random;

/**
 * Standard die producing integers 1-6 with equal probability (FR-014).
 * Easy uses only this die; turn rules and UI are managed separately.
 */
public final class StandardDie implements Die {
    private final Random random;

    /** Creates a standard die with its own random source. */
    public StandardDie() {
        this(new Random());
    }

    /**
     * Allows a seeded or controlled random source for repeatable tests.
     *
     * @param random the random source to roll with
     * @throws NullPointerException if {@code random} is null
     */
    public StandardDie(Random random) {
        this.random = Objects.requireNonNull(random, "random");
    }

    @Override
    public int roll() {
        // nextInt(6) is uniform over 0-5; adding 1 preserves equal probabilities.
        return random.nextInt(6) + 1;
    }
}

package Model.dice;

import java.util.Random;

/**
 * Six-sided special die; its face N gives a movement multiplier of N - 1 (FR-015).
 * Used by {@link UltraBoostStrategy} for the special turn a surprise can grant (SPC-006).
 */
public final class UltraBoostDie implements Die {
    private final StandardDie die;

    /** Creates an UltraBoost die with its own random source. */
    public UltraBoostDie() {
        this(new Random());
    }

    /**
     * @param random the random source to roll with, for example a seeded one in tests
     * @throws NullPointerException if {@code random} is null
     */
    public UltraBoostDie(Random random) {
        die = new StandardDie(random);
    }

    @Override public int roll() {
        return die.roll();
    }
}

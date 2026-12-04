package Model.dice;

import java.util.Random;

/** Six-sided special die; its face N gives a movement multiplier of N - 1. */
public final class UltraBoostDie implements Die {
    private final StandardDie die;

    public UltraBoostDie() {
        this(new Random());
    }

    public UltraBoostDie(Random random) {
        die = new StandardDie(random);
    }

    @Override public int roll() {
        return die.roll();
    }
}

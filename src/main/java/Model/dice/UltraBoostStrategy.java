package Model.dice;

import java.util.Objects;

/**
 * Rolls Standard and UltraBoost once each, independently of the board's ordinary difficulty.
 * Distance is the standard value times (UltraBoost - 1) (FR-015). Used for ordinary Hard turns and the special turn
 * granted by a surprise, Medium games included (SPC-006).
 */
public final class UltraBoostStrategy implements DiceStrategy {
    private final Die standardDie;
    private final Die ultraBoostDie;

    /** Creates the strategy with a new {@link StandardDie} and {@link UltraBoostDie}. */
    public UltraBoostStrategy() {
        this(new StandardDie(), new UltraBoostDie());
    }

    /**
     * @param standardDie the die for the standard value
     * @param ultraBoostDie the die for the multiplier
     * @throws NullPointerException if either die is null
     */
    public UltraBoostStrategy(Die standardDie, Die ultraBoostDie) {
        this.standardDie = Objects.requireNonNull(standardDie, "standardDie");
        this.ultraBoostDie = Objects.requireNonNull(ultraBoostDie, "ultraBoostDie");
    }

    /**
     * @return the standard value, the UltraBoost value and their distance
     * @throws IllegalStateException if a die returns a face outside 1 to 6
     */
    @Override public DiceRoll rollDice() {
        int standard = standardDie.roll();
        int special = ultraBoostDie.roll();
        if (standard < 1 || standard > 6 || special < 1 || special > 6) {
            throw new IllegalStateException("Standard and UltraBoost must return faces 1-6");
        }
        return new DiceRoll(standard, special, standard * (special - 1));
    }
}

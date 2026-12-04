package Model.dice;

import java.util.Objects;

/** Rolls Standard and UltraBoost once each, independently of the board's ordinary difficulty. */
public final class UltraBoostStrategy implements DiceStrategy {
    private final Die standardDie;
    private final Die ultraBoostDie;

    public UltraBoostStrategy() {
        this(new StandardDie(), new UltraBoostDie());
    }

    public UltraBoostStrategy(Die standardDie, Die ultraBoostDie) {
        this.standardDie = Objects.requireNonNull(standardDie, "standardDie");
        this.ultraBoostDie = Objects.requireNonNull(ultraBoostDie, "ultraBoostDie");
    }

    @Override public DiceRoll rollDice() {
        int standard = standardDie.roll();
        int special = ultraBoostDie.roll();
        if (standard < 1 || standard > 6 || special < 1 || special > 6) {
            throw new IllegalStateException("Standard and UltraBoost must return faces 1-6");
        }
        return new DiceRoll(standard, special, standard * (special - 1));
    }
}

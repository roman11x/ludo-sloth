package Model.question;

/**
 * Difficulty of a question, independent of the game difficulty and square color.
 * Each difficulty has an associated number of steps: easy questions have one,
 * medium questions have two, and hard questions have three (QST-005). A correct answer moves
 * that many squares forward, a wrong one that many back.
 */
public enum QuestionDifficulty {
    /** Moves 1 square. */
    EASY(1),
    /** Moves 2 squares. */
    MEDIUM(2),
    /** Moves 3 squares. */
    HARD(3);

    private final int steps;

    /** @param steps squares moved for an answer of this difficulty */
    QuestionDifficulty(int steps) {
        this.steps = steps;
    }

    /**
     * Returns the number of squares moved for this question difficulty.
     *
     * @return the number of squares moved
     */
    public int steps() {
        return steps;
    }
}

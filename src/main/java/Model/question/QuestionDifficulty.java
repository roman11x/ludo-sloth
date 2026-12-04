package Model.question;

/**
 * Difficulty of a question, independent of the game difficulty and square color.
 * Each difficulty has an associated number of steps: easy questions have one,
 * medium questions have two, and hard questions have three (QST-005). A correct answer asks for
 * that many squares forward, a wrong one that many back; the movement rules can shorten or
 * prevent the move (see {@code Game.answerQuestion}).
 */
public enum QuestionDifficulty {
    /** Asks for a move of 1 square. */
    EASY(1),
    /** Asks for a move of 2 squares. */
    MEDIUM(2),
    /** Asks for a move of 3 squares. */
    HARD(3);

    private final int steps;

    /** @param steps squares requested for an answer of this difficulty */
    QuestionDifficulty(int steps) {
        this.steps = steps;
    }

    /**
     * Returns the distance an answer of this difficulty asks for; the actual move can be
     * shorter if a block is in the way.
     *
     * @return the requested number of squares
     */
    public int steps() {
        return steps;
    }
}

package Model.board;

import Model.player.Piece;
import Model.question.QuestionDifficulty;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Fixed square properties and the pieces currently occupying this square.
 *
 * <p>Squares are created by a {@link BoardLayout}. Inside a {@link Board}, each square reads its
 * pieces from the board's own list, so {@link #pieces()} always shows the current occupancy. Which
 * types protect a piece from capture (BRD-009) is decided by {@code MoveRules}, not here.
 */
public final class Square {
    private final Position position;
    private final SquareType type;
    private final SquareColor associatedColor;
    private final SquareStatus status;
    private final QuestionDifficulty questionDifficulty;
    private final List<Piece> pieces;

    /**
     * Creates an unoccupied square without a question difficulty.
     *
     * @param position the square's coordinate
     * @param type any type except {@link SquareType#QUESTION}
     * @param associatedColor its color, {@link SquareColor#NEUTRAL} for none
     * @param status whether pieces can stand on it
     * @throws NullPointerException if any argument is null
     * @throws IllegalArgumentException if {@code type} is QUESTION
     */
    public Square(Position position, SquareType type,
                  SquareColor associatedColor, SquareStatus status) {
        this(position, type, associatedColor, status, null, List.of());
    }

    /**
     * Question squares require a difficulty; all other square types require null.
     *
     * @param position the square's coordinate
     * @param type the square's type
     * @param associatedColor its color, {@link SquareColor#NEUTRAL} for none
     * @param status whether pieces can stand on it
     * @param questionDifficulty the difficulty of a QUESTION square, otherwise null
     * @throws NullPointerException if any argument except {@code questionDifficulty} is null
     * @throws IllegalArgumentException if {@code questionDifficulty} doesn't match the type
     */
    public Square(Position position, SquareType type, SquareColor associatedColor,
                  SquareStatus status, QuestionDifficulty questionDifficulty) {
        this(position, type, associatedColor, status, questionDifficulty, List.of());
    }

    /** Read-only view of the backing list privately owned by a Board cell. */
    Square(Position position, SquareType type, SquareColor associatedColor,
           SquareStatus status, List<Piece> pieces) {
        this(position, type, associatedColor, status, null, pieces);
    }

    /**
     * Full constructor that all others call. {@link Board} passes its cell's live piece list here;
     * the square keeps only a read-only view of it.
     */
    Square(Position position, SquareType type, SquareColor associatedColor,
           SquareStatus status, QuestionDifficulty questionDifficulty, List<Piece> pieces) {
        this.position = Objects.requireNonNull(position, "position");
        this.type = Objects.requireNonNull(type, "type");
        this.associatedColor = Objects.requireNonNull(associatedColor,
                "Use NEUTRAL for an unassociated square");
        this.status = Objects.requireNonNull(status, "status");
        if ((type == SquareType.QUESTION) != (questionDifficulty != null)) {
            throw new IllegalArgumentException(
                    "Question difficulty is required exactly for QUESTION squares");
        }
        this.questionDifficulty = questionDifficulty;
        this.pieces = Collections.unmodifiableList(Objects.requireNonNull(pieces, "pieces"));
    }

    /** @return the square's coordinate */
    public Position position() {
        return position;
    }

    /** @return the square's type */
    public SquareType type() {
        return type;
    }

    /** @return the color the square belongs to, {@link SquareColor#NEUTRAL} for none */
    public SquareColor associatedColor() {
        return associatedColor;
    }

    /** @return whether pieces can stand on this square */
    public SquareStatus status() {
        return status;
    }

    /** Returns null for squares that are not QUESTION squares. */
    public QuestionDifficulty questionDifficulty() {
        return questionDifficulty;
    }

    /** Read-only snapshot; changing occupancy is coordinated by Board. */
    public List<Piece> pieces() {
        return List.copyOf(pieces);
    }

}

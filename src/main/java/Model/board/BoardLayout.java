package Model.board;

import Model.question.QuestionDifficulty;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Random;

/**
 * Template Method: fixed construction order, with geometry supplied by each layout.
 *
 * <p>{@link #build(Random)} is final and always runs the same steps: fill the 19x19 grid with
 * inactive empty squares, then call {@link #createCommonSquares}, {@link #createStartsAndArrows},
 * {@link #createHomesAndCastles} and {@link #placeSpecialSquares}, in that order. Each difficulty
 * ({@link EasyLayout}, {@link MediumLayout}, {@link HardLayout}) implements the four steps. The steps are protected so
 * that callers outside the layouts can only get a finished board, never a half-built one.
 */
public abstract class BoardLayout {
    /**
     * Builds a new board, placing the special squares with a fresh {@link Random}.
     *
     * @return a new, empty board
     */
    public final Board build() {
        return build(new Random());
    }

    /**
     * Each build uses fresh definitions and produces independent board occupancy.
     *
     * @param random source for {@link #placeSpecialSquares}; tests pass a seeded one to get the
     *               same layout every time
     * @return a new, empty board
     */
    public final Board build(Random random) {
        Objects.requireNonNull(random, "random");
        Square[][] squares = new Square[Board.STORAGE_SIZE][Board.STORAGE_SIZE];
        for (int row = 0; row < Board.STORAGE_SIZE; row++) {
            for (int column = 0; column < Board.STORAGE_SIZE; column++) {
                defineSquare(squares, row, column, SquareType.EMPTY,
                        SquareColor.NEUTRAL, SquareStatus.INACTIVE);
            }
        }
        createCommonSquares(squares);
        createStartsAndArrows(squares);
        createHomesAndCastles(squares);
        placeSpecialSquares(squares, random);
        return new Board(squares);
    }

    /**
     * Step 1: defines the shared path squares that every color moves along (BRD-001).
     *
     * @param squares the grid being built, indexed {@code [row][column]}
     */
    protected abstract void createCommonSquares(Square[][] squares);

    /**
     * Step 2: defines each color's Start Square and arrows (BRD-003).
     *
     * @param squares the grid being built, indexed {@code [row][column]}
     */
    protected abstract void createStartsAndArrows(Square[][] squares);

    /**
     * Step 3: defines each color's Castle, Home Path and the central Finishing Square (BRD-001).
     *
     * @param squares the grid being built, indexed {@code [row][column]}
     */
    protected abstract void createHomesAndCastles(Square[][] squares);

    /**
     * Step 4: randomly turns regular common-path squares into this difficulty's protected, question
     * and surprise squares (BRD-005). Runs last, so Starts and arrows already exist and are skipped.
     *
     * @param squares the grid being built, indexed {@code [row][column]}
     * @param random source for choosing the squares
     */
    protected abstract void placeSpecialSquares(Square[][] squares, Random random);

    /**
     * Defines one square of any type except {@link SquareType#QUESTION}, replacing what was there.
     *
     * @param squares the grid being built
     * @param row row index, 0 to 18
     * @param column column index, 0 to 18
     * @param type the square's type
     * @param color its color association, {@link SquareColor#NEUTRAL} for none
     * @param status whether pieces can stand on it
     */
    protected final void defineSquare(Square[][] squares, int row, int column,
                                      SquareType type, SquareColor color, SquareStatus status) {
        defineSquare(squares, row, column, type, color, status, null);
    }

    /**
     * Defines one square, replacing what was there. Question squares need this overload to give
     * their difficulty.
     *
     * @param squares the grid being built
     * @param row row index, 0 to 18
     * @param column column index, 0 to 18
     * @param type the square's type
     * @param color its color association, {@link SquareColor#NEUTRAL} for none
     * @param status whether pieces can stand on it
     * @param questionDifficulty required for {@link SquareType#QUESTION}, null for every other type
     * @throws IllegalArgumentException if {@code questionDifficulty} doesn't match the type
     */
    protected final void defineSquare(Square[][] squares, int row, int column,
                                      SquareType type, SquareColor color, SquareStatus status,
                                      QuestionDifficulty questionDifficulty) {
        squares[row][column] = new Square(new Position(row, column), type, color,
                status, questionDifficulty);
    }

    /**
     * Defines a square ring of regular path squares, the shape of every path outside the Easy one.
     *
     * @param squares the grid being built
     * @param min the ring's first row and column
     * @param max the ring's last row and column
     */
    protected final void defineRing(Square[][] squares, int min, int max) {
        for (int coordinate = min; coordinate <= max; coordinate++) {
            defineSquare(squares, min, coordinate, SquareType.NORMAL, SquareColor.NEUTRAL, SquareStatus.ACTIVE);
            defineSquare(squares, max, coordinate, SquareType.NORMAL, SquareColor.NEUTRAL, SquareStatus.ACTIVE);
            defineSquare(squares, coordinate, min, SquareType.NORMAL, SquareColor.NEUTRAL, SquareStatus.ACTIVE);
            defineSquare(squares, coordinate, max, SquareType.NORMAL, SquareColor.NEUTRAL, SquareStatus.ACTIVE);
        }
    }

    /**
     * Defines the four Start Squares on the corners of a ring made by {@link #defineRing}.
     *
     * @param squares the grid being built
     * @param min the ring's first row and column
     * @param max the ring's last row and column
     */
    protected final void defineCornerStarts(Square[][] squares, int min, int max) {
        defineSquare(squares, min, min, SquareType.START, SquareColor.GREEN, SquareStatus.ACTIVE);
        defineSquare(squares, min, max, SquareType.START, SquareColor.YELLOW, SquareStatus.ACTIVE);
        defineSquare(squares, max, max, SquareType.START, SquareColor.BLUE, SquareStatus.ACTIVE);
        defineSquare(squares, max, min, SquareType.START, SquareColor.RED, SquareStatus.ACTIVE);
    }

    /**
     * Turns randomly chosen regular path squares into special ones. All of them come from one pool,
     * and a chosen square leaves it, so two special squares never overlap.
     *
     * @param squares the grid being built
     * @param random source for choosing the squares
     * @param protectedSquares how many protected squares to place
     * @param questionsPerDifficulty how many question squares to place for each question difficulty
     * @param surprises how many surprise squares to place
     */
    protected final void placeRandomly(Square[][] squares, Random random, int protectedSquares,
                                       int questionsPerDifficulty, int surprises) {
        List<Position> candidates = new ArrayList<>();
        for (Square[] row : squares) {
            for (Square square : row) {
                if (square.status() == SquareStatus.ACTIVE && square.type() == SquareType.NORMAL) {
                    candidates.add(square.position());
                }
            }
        }
        for (int count = 0; count < protectedSquares; count++) {
            placeRandomSquare(squares, candidates, random, SquareType.PROTECTED, null);
        }
        for (QuestionDifficulty difficulty : QuestionDifficulty.values()) {
            for (int count = 0; count < questionsPerDifficulty; count++) {
                placeRandomSquare(squares, candidates, random, SquareType.QUESTION, difficulty);
            }
        }
        for (int count = 0; count < surprises; count++) {
            placeRandomSquare(squares, candidates, random, SquareType.SURPRISE, null);
        }
    }

    private void placeRandomSquare(Square[][] squares, List<Position> candidates, Random random,
                                   SquareType type, QuestionDifficulty questionDifficulty) {
        Position position = candidates.remove(random.nextInt(candidates.size()));
        defineSquare(squares, position.row(), position.column(), type,
                SquareColor.NEUTRAL, SquareStatus.ACTIVE, questionDifficulty);
    }
}

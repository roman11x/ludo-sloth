package Model.board;

import java.util.Random;

/** Medium geometry with per-game protected, question and surprise square placement. */
public final class MediumLayout extends BoardLayout {
    private static final int MIN = 1;
    private static final int MAX = 17;
    private static final int PROTECTED_SQUARES = 8;
    private static final int QUESTIONS_PER_DIFFICULTY = 2;
    private static final int SURPRISES = 2;
    private final EasyLayout innerLayout = new EasyLayout();

    @Override
    protected void createCommonSquares(Square[][] squares) {
        innerLayout.createCommonSquares(squares);
        // The perimeter of a 17x17 square contains 64 distinct cells.
        defineRing(squares, MIN, MAX);
    }

    @Override
    protected void createStartsAndArrows(Square[][] squares) {
        innerLayout.createStartsAndArrows(squares);
        // Medium has four Starts on the outer ring; the former Easy Starts become ordinary cells.
        defineSquare(squares, 8, 3, SquareType.NORMAL, SquareColor.NEUTRAL, SquareStatus.ACTIVE);
        defineSquare(squares, 3, 10, SquareType.NORMAL, SquareColor.NEUTRAL, SquareStatus.ACTIVE);
        defineSquare(squares, 10, 15, SquareType.NORMAL, SquareColor.NEUTRAL, SquareStatus.ACTIVE);
        defineSquare(squares, 15, 8, SquareType.NORMAL, SquareColor.NEUTRAL, SquareStatus.ACTIVE);

        defineCornerStarts(squares, MIN, MAX);

        defineSquare(squares, 8, MIN, SquareType.ARROW, SquareColor.GREEN, SquareStatus.ACTIVE);
        defineSquare(squares, MIN, 10, SquareType.ARROW, SquareColor.YELLOW, SquareStatus.ACTIVE);
        defineSquare(squares, 10, MAX, SquareType.ARROW, SquareColor.BLUE, SquareStatus.ACTIVE);
        defineSquare(squares, MAX, 8, SquareType.ARROW, SquareColor.RED, SquareStatus.ACTIVE);
    }

    @Override
    protected void createHomesAndCastles(Square[][] squares) {
        innerLayout.createHomesAndCastles(squares);
    }

    @Override
    protected void placeSpecialSquares(Square[][] squares, Random random) {
        placeRandomly(squares, random, PROTECTED_SQUARES, QUESTIONS_PER_DIFFICULTY, SURPRISES);
    }
}

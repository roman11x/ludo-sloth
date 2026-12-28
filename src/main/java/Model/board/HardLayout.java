package Model.board;

import java.util.Random;

/** Hard geometry with three common paths and per-game special-square placement (BRD-001–005). */
public final class HardLayout extends BoardLayout {
    private static final int MIN = 0;
    private static final int MAX = Board.STORAGE_SIZE - 1;
    private static final int PROTECTED_SQUARES = 12;
    private static final int QUESTIONS_PER_DIFFICULTY = 3;
    private static final int SURPRISES = 3;
    private final MediumLayout innerLayout = new MediumLayout();

    @Override
    protected void createCommonSquares(Square[][] squares) {
        innerLayout.createCommonSquares(squares);
        // Add the 72 distinct cells on the perimeter of the global 19x19 matrix.
        defineRing(squares, MIN, MAX);
    }

    @Override
    protected void createStartsAndArrows(Square[][] squares) {
        innerLayout.createStartsAndArrows(squares);
        // Only the outermost path has Starts; Medium's former Starts rejoin the ordinary pool.
        defineSquare(squares, 1, 1, SquareType.NORMAL, SquareColor.NEUTRAL, SquareStatus.ACTIVE);
        defineSquare(squares, 1, 17, SquareType.NORMAL, SquareColor.NEUTRAL, SquareStatus.ACTIVE);
        defineSquare(squares, 17, 17, SquareType.NORMAL, SquareColor.NEUTRAL, SquareStatus.ACTIVE);
        defineSquare(squares, 17, 1, SquareType.NORMAL, SquareColor.NEUTRAL, SquareStatus.ACTIVE);

        defineCornerStarts(squares, MIN, MAX);

        // Each new arrow is diagonally outward from the adjacent Medium arrow, toward its Castle.
        defineSquare(squares, 7, MIN, SquareType.ARROW, SquareColor.GREEN, SquareStatus.ACTIVE);
        defineSquare(squares, MIN, 11, SquareType.ARROW, SquareColor.YELLOW, SquareStatus.ACTIVE);
        defineSquare(squares, 11, MAX, SquareType.ARROW, SquareColor.BLUE, SquareStatus.ACTIVE);
        defineSquare(squares, MAX, 7, SquareType.ARROW, SquareColor.RED, SquareStatus.ACTIVE);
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

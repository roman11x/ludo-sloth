package Model.board;

import Model.question.QuestionDifficulty;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Hard geometry with three common paths and per-game special-square placement (BRD-001–005). */
public final class HardLayout extends BoardLayout {
    private static final int MIN = 0;
    private static final int MAX = Board.STORAGE_SIZE - 1;
    private final MediumLayout innerLayout = new MediumLayout();

    @Override
    protected void createCommonSquares(Square[][] squares) {
        innerLayout.createCommonSquares(squares);
        // Add the 72 distinct cells on the perimeter of the global 19x19 matrix.
        for (int coordinate = MIN; coordinate <= MAX; coordinate++) {
            defineSquare(squares, MIN, coordinate, SquareType.NORMAL, SquareColor.NEUTRAL, SquareStatus.ACTIVE);
            defineSquare(squares, MAX, coordinate, SquareType.NORMAL, SquareColor.NEUTRAL, SquareStatus.ACTIVE);
            defineSquare(squares, coordinate, MIN, SquareType.NORMAL, SquareColor.NEUTRAL, SquareStatus.ACTIVE);
            defineSquare(squares, coordinate, MAX, SquareType.NORMAL, SquareColor.NEUTRAL, SquareStatus.ACTIVE);
        }
    }

    @Override
    protected void createStartsAndArrows(Square[][] squares) {
        innerLayout.createStartsAndArrows(squares);
        // Only the outermost path has Starts; Medium's former Starts rejoin the ordinary pool.
        defineSquare(squares, 1, 1, SquareType.NORMAL, SquareColor.NEUTRAL, SquareStatus.ACTIVE);
        defineSquare(squares, 1, 17, SquareType.NORMAL, SquareColor.NEUTRAL, SquareStatus.ACTIVE);
        defineSquare(squares, 17, 17, SquareType.NORMAL, SquareColor.NEUTRAL, SquareStatus.ACTIVE);
        defineSquare(squares, 17, 1, SquareType.NORMAL, SquareColor.NEUTRAL, SquareStatus.ACTIVE);

        defineSquare(squares, MIN, MIN, SquareType.START, SquareColor.GREEN, SquareStatus.ACTIVE);
        defineSquare(squares, MIN, MAX, SquareType.START, SquareColor.YELLOW, SquareStatus.ACTIVE);
        defineSquare(squares, MAX, MAX, SquareType.START, SquareColor.BLUE, SquareStatus.ACTIVE);
        defineSquare(squares, MAX, MIN, SquareType.START, SquareColor.RED, SquareStatus.ACTIVE);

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
        List<Position> candidates = new ArrayList<>();
        for (Square[] row : squares) {
            for (Square square : row) {
                if (square.status() == SquareStatus.ACTIVE && square.type() == SquareType.NORMAL) {
                    candidates.add(square.position());
                }
            }
        }
        // One pool for all three paths; remove selections to prevent overlapping special squares.
        for (int count = 0; count < 12; count++) {
            placeRandomSquare(squares, candidates, random, SquareType.PROTECTED, null);
        }
        for (QuestionDifficulty difficulty : QuestionDifficulty.values()) {
            for (int count = 0; count < 3; count++) {
                placeRandomSquare(squares, candidates, random, SquareType.QUESTION, difficulty);
            }
        }
        for (int count = 0; count < 3; count++) {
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

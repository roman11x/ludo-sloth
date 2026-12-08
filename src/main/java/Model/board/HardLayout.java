package Model.board;

import java.util.Random;

/**
 * Construction contract for the Hard board; geometry will be implemented in task B01.
 * Until then, each step rejects construction so callers cannot receive an incomplete board.
 */
public final class HardLayout extends BoardLayout {
    private static final String NOT_IMPLEMENTED = "Hard board layout is not implemented yet (B01)";

    @Override
    protected void createCommonSquares(Square[][] squares) {
        throw new UnsupportedOperationException(NOT_IMPLEMENTED);
    }

    @Override
    protected void createStartsAndArrows(Square[][] squares) {
        throw new UnsupportedOperationException(NOT_IMPLEMENTED);
    }

    @Override
    protected void createHomesAndCastles(Square[][] squares) {
        throw new UnsupportedOperationException(NOT_IMPLEMENTED);
    }

    @Override
    protected void placeSpecialSquares(Square[][] squares, Random random) {
        throw new UnsupportedOperationException(NOT_IMPLEMENTED);
    }
}

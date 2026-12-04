package Model.board;

/**
 * Test-only layout that copies every square of a real layout except the special squares, which the
 * test places itself by overriding {@link #placeSpecialSquares(Square[][], java.util.Random)}.
 * It lives in the board's package because only that package may call the real layout's protected
 * template steps; tests in other packages extend it instead of delegating to those steps themselves.
 */
public abstract class CopiedLayout extends BoardLayout {
    private final BoardLayout base; // real layout whose ordinary squares are copied

    /** @param base the real layout (for example {@code new EasyLayout()}) to copy */
    protected CopiedLayout(BoardLayout base) {
        this.base = base;
    }

    @Override protected final void createCommonSquares(Square[][] squares) { base.createCommonSquares(squares); }

    @Override protected final void createStartsAndArrows(Square[][] squares) { base.createStartsAndArrows(squares); }

    @Override protected final void createHomesAndCastles(Square[][] squares) { base.createHomesAndCastles(squares); }
}

package Model.board;

/**
 * Kinds of squares, including unused cells of the global matrix.
 */
public enum SquareType {
    EMPTY,
    NORMAL,
    START,
    ARROW,
    PROTECTED,
    QUESTION,
    SURPRISE,
    CASTLE,
    HOME_PATH,
    FINISHING
}

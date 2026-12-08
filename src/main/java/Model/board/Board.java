package Model.board;

import Model.player.Piece;
import Model.player.PlayerColor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;

/**
 * Per-game board with fixed square definitions and changing piece occupancy.
 * Every coordinate has a Square with a separate activity status.
 * Coordinates use the global 19x19 matrix; player routes are maintained separately.
 *
 * <p>Board only records where pieces are. It does not check turns, captures, blocks or whether a
 * move is legal: {@code MoveRules} and {@code Game} decide that before calling
 * {@link #placePiece} or {@link #movePiece}. A captured piece stays on the board: Game moves it to
 * a free Castle square with {@link #movePiece}. The one rule Board enforces
 * itself is that at most four pieces of one color share a square (FR-050).
 *
 * <p>Boards are built by a {@link BoardLayout}; use {@link #createEasy()} or
 * {@link #createMedium()}. {@link #createHard()} is reserved for the upcoming Hard layout
 * and currently rejects construction until that layout is implemented.
 */
public final class Board {
    public static final int STORAGE_SIZE = 19;

    private final Cell[][] cells = new Cell[STORAGE_SIZE][STORAGE_SIZE];

    /** Only Board can access or mutate a cell's backing occupancy list. */
    private static final class Cell {
        private final List<Piece> pieces = new ArrayList<>();
        private final Square square;

        private Cell(Square definition) {
            square = new Square(definition.position(), definition.type(),
                    definition.associatedColor(), definition.status(),
                    definition.questionDifficulty(), pieces);
        }
    }

    /** Copies layout definitions into fresh cells with board-owned occupancy. */
    Board(Square[][] definitions) {
        for (int row = 0; row < STORAGE_SIZE; row++) {
            for (int column = 0; column < STORAGE_SIZE; column++) {
                cells[row][column] = new Cell(definitions[row][column]);
            }
        }
    }

    /**
     * Creates Easy geometry and randomly places four protected squares.
     *
     * @return a new, empty Easy board
     */
    public static Board createEasy() {
        return new EasyLayout().build();
    }

    /**
     * Allows reproducible layouts in tests by supplying a seeded Random.
     *
     * @param random source for placing the protected squares
     * @return a new, empty Easy board
     */
    public static Board createEasy(Random random) {
        return new EasyLayout().build(random);
    }

    /**
     * Creates Medium geometry and randomly places 8 protected, 6 question and 2 surprise squares
     * (BRD-005).
     *
     * @return a new, empty Medium board
     */
    public static Board createMedium() {
        return new MediumLayout().build();
    }

    /**
     * Allows reproducible Medium layouts by supplying a seeded Random.
     *
     * @param random source for placing the special squares
     * @return a new, empty Medium board
     */
    public static Board createMedium(Random random) {
        return new MediumLayout().build(random);
    }

    /**
     * Entry point for Hard board construction; geometry is not implemented yet (B01).
     *
     * @return a new, empty Hard board once the layout is implemented
     * @throws UnsupportedOperationException while the Hard layout is not implemented
     */
    public static Board createHard() {
        return new HardLayout().build();
    }

    /**
     * Hard construction with a supplied random source, matching the Easy and Medium factories.
     *
     * @param random source for placing special squares once the layout is implemented
     * @return a new, empty Hard board once the layout is implemented
     * @throws NullPointerException if random is null
     * @throws UnsupportedOperationException while the Hard layout is not implemented
     */
    public static Board createHard(Random random) {
        return new HardLayout().build(random);
    }

    /** Whether the coordinate is inside the storage matrix, active or not. */
    public boolean isWithinBounds(Position position) {
        Objects.requireNonNull(position, "position");
        return position.row() >= 0 && position.row() < STORAGE_SIZE
                && position.column() >= 0 && position.column() < STORAGE_SIZE;
    }

    /**
     * Returns any cell, including inactive Castle and empty cells. Only out-of-bounds cells are rejected.
     *
     * @param position the coordinate to look up
     * @return the square at that coordinate
     * @throws IllegalArgumentException if the position is outside the 19x19 matrix
     */
    public Square squareAt(Position position) {
        return cellAt(position).square;
    }

    /**
     * Whether pieces can stand on this coordinate: it is inside the matrix and its square is
     * {@link SquareStatus#ACTIVE}. Never throws for out-of-bounds positions.
     *
     * @param position the coordinate to check
     * @return true for an in-bounds, active square
     */
    public boolean isActive(Position position) {
        return isWithinBounds(position)
                && squareAt(position).status() == SquareStatus.ACTIVE;
    }

    /**
     * The pieces on one square, in the order they arrived.
     *
     * @param position the coordinate to look up
     * @return a read-only copy; changing the board later does not change it
     * @throws IllegalArgumentException if the position is outside the 19x19 matrix
     */
    public List<Piece> piecesAt(Position position) {
        return squareAt(position).pieces();
    }

    /**
     * Derived snapshot, not a second stored copy of piece locations.
     *
     * @return every occupied square's position mapped to its pieces; empty squares are left out
     */
    public Map<Position, List<Piece>> occupancy() {
        Map<Position, List<Piece>> snapshot = new HashMap<>();
        for (Cell[] row : cells) {
            for (Cell cell : row) {
                Square square = cell.square;
                List<Piece> pieces = square.pieces();
                if (!pieces.isEmpty()) snapshot.put(square.position(), pieces);
            }
        }
        return Map.copyOf(snapshot);
    }

    /**
     * Whether any piece is on the board. {@code Game} requires a board without pieces when a game
     * starts, because it places every piece on its Castle squares itself (BRD-011).
     *
     * @return true if at least one square is occupied
     */
    public boolean hasPieces() {
        for (Cell[] row : cells) {
            for (Cell cell : row) {
                Square square = cell.square;
                if (!square.pieces().isEmpty()) return true;
            }
        }
        return false;
    }

    /**
     * Places an unplaced piece on an active square without duplicating it.
     * Turn, capture, blocking and movement legality are checked separately.
     *
     * @param piece a piece that is not on this board yet
     * @param position an active square
     * @throws IllegalArgumentException if the square is inactive or outside the board, the piece is
     *         already on the board, or the square already holds four pieces of that color (FR-050)
     */
    public void placePiece(Piece piece, Position position) {
        Objects.requireNonNull(piece, "piece");
        Square destination = squareAt(position);
        if (destination.status() != SquareStatus.ACTIVE) {
            throw new IllegalArgumentException("Cannot place a piece on an inactive square");
        }
        for (Cell[] row : cells) {
            for (Cell cell : row) {
                Square square = cell.square;
                if (square.pieces().contains(piece)) {
                    throw new IllegalArgumentException("Piece is already on this board: " + piece);
                }
            }
        }
        addPiece(cellAt(position), piece);
    }

    /**
     * Removes a piece from the stated square; rejects incorrect source locations.
     * The game itself never removes pieces (captures use {@link #movePiece}).
     *
     * @param piece the piece to remove
     * @param position the square it is on
     * @throws IllegalArgumentException if the piece is not on that square
     */
    public void removePiece(Piece piece, Position position) {
        Objects.requireNonNull(piece, "piece");
        if (!cellAt(position).pieces.remove(piece)) {
            throw new IllegalArgumentException("Piece is not at " + position);
        }
    }

    /**
     * Relocates occupancy after the caller has validated movement rules.
     * Destination validation happens before removing the source piece, so a
     * rejected relocation leaves occupancy unchanged. No capture is performed.
     *
     * @param piece the piece to move
     * @param from the square it is on now
     * @param to a different, active square
     * @throws IllegalArgumentException if the piece is not at {@code from}, {@code to} equals
     *         {@code from} or is inactive, or {@code to} already holds four pieces of that color
     */
    public void movePiece(Piece piece, Position from, Position to) {
        Objects.requireNonNull(piece, "piece");
        Square source = squareAt(from);
        Square destination = squareAt(to);
        if (!source.pieces().contains(piece)) {
            throw new IllegalArgumentException("Piece is not at " + from);
        }
        if (from.equals(to) || destination.status() != SquareStatus.ACTIVE) {
            throw new IllegalArgumentException("Destination must be a different active square");
        }
        addPiece(cellAt(to), piece);
        cellAt(from).pieces.remove(piece);
    }

    /**
     * The color's Start Square, where its pieces enter the board from Castle.
     *
     * @param color the player color
     * @return the position of that color's START square
     * @throws IllegalStateException if the layout defines no Start for this color
     */
    public Position startFor(PlayerColor color) {
        return findPosition(SquareType.START, color);
    }

    /** Innermost arrow leading to this color's Home Path, also on multi-ring boards. */
    public Position arrowFor(PlayerColor color) {
        return arrowsFor(color).getLast();
    }

    /** All arrows for the color, ordered from the outermost path toward Home. */
    public List<Position> arrowsFor(PlayerColor color) {
        SquareColor associatedColor = SquareColor.fromPlayerColor(
                Objects.requireNonNull(color, "color"));
        List<Position> arrows = new ArrayList<>();
        for (Cell[] row : cells) {
            for (Cell cell : row) {
                Square square = cell.square;
                if (square.type() == SquareType.ARROW && square.associatedColor() == associatedColor) {
                    arrows.add(square.position());
                }
            }
        }
        if (arrows.isEmpty()) throw new IllegalStateException("Missing ARROW for " + color);
        int center = STORAGE_SIZE / 2;
        arrows.sort(Comparator.comparingInt((Position p) ->
                Math.abs(p.row() - center) + Math.abs(p.column() - center)).reversed());
        return List.copyOf(arrows);
    }

    private Position findPosition(SquareType type, PlayerColor color) {
        SquareColor associatedColor = SquareColor.fromPlayerColor(
                Objects.requireNonNull(color, "color"));
        for (Cell[] row : cells) {
            for (Cell cell : row) {
                Square square = cell.square;
                if (square.type() == type && square.associatedColor() == associatedColor) {
                    return square.position();
                }
            }
        }
        throw new IllegalStateException("Missing " + type + " for " + color);
    }

    private Cell cellAt(Position position) {
        if (!isWithinBounds(position)) {
            throw new IllegalArgumentException("Position is outside the board: " + position);
        }
        return cells[position.row()][position.column()];
    }

    private void addPiece(Cell cell, Piece piece) {
        if (cell.pieces.contains(piece)) {
            throw new IllegalArgumentException("Piece is already on this square");
        }
        if (cell.pieces.stream().filter(p -> p.color() == piece.color()).count() >= 4) {
            throw new IllegalArgumentException("At most four pieces of one color per square");
        }
        cell.pieces.add(piece);
    }

}

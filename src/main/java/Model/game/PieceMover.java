package Model.game;

import Model.board.Board;
import Model.board.Position;
import Model.board.Square;
import Model.board.SquareColor;
import Model.board.SquareStatus;
import Model.board.SquareType;
import Model.player.Piece;
import Model.player.Player;
import Model.player.PlayerColor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Changes where the pieces are on one game's board: places them, moves them and captures.
 * <p>
 * It reports what happened and knows nothing about turns or listeners; {@link Game} decides which
 * events to announce. The caller has already checked that a move is legal.
 */
final class PieceMover {
    /**
     * A captured piece.
     *
     * @param piece the piece that was captured
     * @param castleSlot the Castle square it was sent back to
     */
    record Capture(Piece piece, Position castleSlot) { }

    private final Board board;
    private final MoveRules moveRules;

    PieceMover(Board board, MoveRules moveRules) {
        this.board = board;
        this.moveRules = moveRules;
    }

    /** Puts every player's pieces in their Castle, piece 1 in the first slot (BRD-011). */
    void placeInCastles(List<Player> players) {
        for (Player player : players) {
            List<Position> slots = castleSlots(player.color());
            if (slots.size() != player.pieces().size()) {
                throw new IllegalStateException("Castle must have one active slot per piece");
            }
            for (int i = 0; i < player.pieces().size(); i++) {
                board.placePiece(player.pieces().get(i), slots.get(i));
            }
        }
    }

    /**
     * Moves the piece to the end of its path and captures a lone opponent there, unless the square
     * is protected (FR-041, FR-043). If the move fails, the capture is undone, so the board is
     * unchanged.
     *
     * @return the capture, or empty if nothing was captured
     * @throws IllegalArgumentException if the piece can't be moved between these squares
     * @throws IllegalStateException if an unprotected destination holds more than one opponent
     */
    Optional<Capture> move(MoveCandidate move) {
        Optional<Capture> capture = captureAt(move);
        try {
            board.movePiece(move.piece(), move.source(), move.destination());
        } catch (RuntimeException failure) {
            capture.ifPresent(taken -> board.movePiece(taken.piece(), taken.castleSlot(), move.destination()));
            throw failure;
        }
        return capture;
    }

    private Optional<Capture> captureAt(MoveCandidate move) {
        Square destination = board.squareAt(move.destination());
        List<Piece> opponents = destination.pieces().stream()
                .filter(piece -> piece.color() != move.piece().color()).toList();
        if (moveRules.isProtectedFromCapture(destination) || opponents.isEmpty()) {
            return Optional.empty();
        }
        if (opponents.size() != 1) {
            throw new IllegalStateException("Unprotected capture requires exactly one opponent");
        }
        Piece captured = opponents.getFirst();
        Position castleSlot = emptyCastleSlot(captured.color());
        board.movePiece(captured, move.destination(), castleSlot);
        return Optional.of(new Capture(captured, castleSlot));
    }

    /** Moves the piece straight to the end of its path, without capturing. */
    void transfer(MoveCandidate move) {
        board.movePiece(move.piece(), move.source(), move.destination());
    }

    /** @throws IllegalStateException if the piece is not on this board */
    Position positionOf(Piece piece) {
        return board.occupancy().entrySet().stream().filter(entry -> entry.getValue().contains(piece))
                .map(Map.Entry::getKey).findFirst()
                .orElseThrow(() -> new IllegalStateException("Piece is not on this board: " + piece));
    }

    /** The Castle slot this piece returns to: its original one, or another if that is occupied. */
    Position castleSlotFor(Piece piece) {
        Position originalSlot = castleSlots(piece.color()).get(piece.number() - 1);
        // Captures use any free Castle slot, so the original numbered slot may already be occupied.
        return board.piecesAt(originalSlot).isEmpty() ? originalSlot : emptyCastleSlot(piece.color());
    }

    private Position emptyCastleSlot(PlayerColor color) {
        return castleSlots(color).stream()
                .filter(position -> board.piecesAt(position).isEmpty())
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No empty Castle slot for " + color));
    }

    /** The color's active Castle squares, in row and column order. */
    private List<Position> castleSlots(PlayerColor color) {
        List<Position> slots = new ArrayList<>();
        SquareColor castleColor = SquareColor.fromPlayerColor(color);
        for (int row = 0; row < Board.STORAGE_SIZE; row++) {
            for (int column = 0; column < Board.STORAGE_SIZE; column++) {
                Square square = board.squareAt(new Position(row, column));
                if (square.type() == SquareType.CASTLE
                        && square.status() == SquareStatus.ACTIVE
                        && square.associatedColor() == castleColor) {
                    slots.add(square.position());
                }
            }
        }
        return slots;
    }
}

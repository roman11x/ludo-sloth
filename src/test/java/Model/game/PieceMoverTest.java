package Model.game;

import Model.board.Board;
import Model.board.PlayerRouteFactory;
import Model.board.Position;
import Model.board.SquareType;
import Model.player.Piece;
import Model.player.Player;
import Model.player.PlayerColor;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class PieceMoverTest {
    private static final Player GREEN = new Player("Green", PlayerColor.GREEN);
    private static final Player RED = new Player("Red", PlayerColor.RED);
    private static final Piece MOVING = GREEN.pieces().getFirst();
    private static final Piece VICTIM = RED.pieces().getFirst();

    private final Board board = Board.createEasy(new Random(42));
    private final List<Position> route = PlayerRouteFactory.createEasy().get(PlayerColor.GREEN).positions();
    private final PieceMover mover = new PieceMover(board, new MoveRules());

    @BeforeEach
    void placePieces() {
        mover.placeInCastles(List.of(GREEN, RED));
    }

    private int firstIndexOf(SquareType type) {
        int index = 1;
        while (board.squareAt(route.get(index)).type() != type) index++;
        return index;
    }

    private void put(Piece piece, Position position) {
        board.movePiece(piece, mover.positionOf(piece), position);
    }

    private MoveCandidate moveTo(int target) {
        return new MoveCandidate(MOVING, route.get(target - 1), List.of(route.get(target)));
    }

    @Test
    void capturingSendsTheOpponentBackAndReportsWhere() {
        int target = firstIndexOf(SquareType.NORMAL);
        Position castle = mover.positionOf(VICTIM);
        put(MOVING, route.get(target - 1));
        put(VICTIM, route.get(target));

        assertEquals(Optional.of(new PieceMover.Capture(VICTIM, castle)), mover.move(moveTo(target)));

        assertEquals(List.of(MOVING), board.piecesAt(route.get(target)));
        assertEquals(castle, mover.positionOf(VICTIM));
    }

    @Test
    void aProtectedSquareIsSharedWithoutACapture() {
        int target = firstIndexOf(SquareType.PROTECTED);
        put(MOVING, route.get(target - 1));
        put(VICTIM, route.get(target));

        assertEquals(Optional.empty(), mover.move(moveTo(target)));

        assertTrue(board.piecesAt(route.get(target)).containsAll(List.of(MOVING, VICTIM)));
    }

    @Test
    void aFailedMoveUndoesTheCapture() {
        int target = firstIndexOf(SquareType.NORMAL);
        put(VICTIM, route.get(target));
        var before = board.occupancy();

        // The moving piece is still in its Castle, not on the square the move starts from.
        assertThrows(IllegalArgumentException.class, () -> mover.move(moveTo(target)));

        assertEquals(before, board.occupancy());
    }

    @Test
    void aTransferNeverCaptures() {
        int target = firstIndexOf(SquareType.NORMAL);
        put(MOVING, route.get(target - 1));
        put(VICTIM, route.get(target));

        mover.transfer(moveTo(target));

        assertTrue(board.piecesAt(route.get(target)).containsAll(List.of(MOVING, VICTIM)));
    }

    @Test
    void aPieceReturnsToAnotherSlotWhenItsOwnIsOccupied() {
        Piece first = GREEN.pieces().getFirst();
        Piece second = GREEN.pieces().get(1);
        Position firstSlot = mover.positionOf(first);
        Position secondSlot = mover.positionOf(second);
        put(first, route.getFirst());
        assertEquals(firstSlot, mover.castleSlotFor(first));

        put(second, firstSlot);

        assertEquals(secondSlot, mover.castleSlotFor(first));
    }
}

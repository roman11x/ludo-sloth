package Model.game;

import Model.board.Board;
import Model.board.PlayerRoute;
import Model.board.PlayerRouteFactory;
import Model.board.Position;
import Model.board.Square;
import Model.board.SquareColor;
import Model.board.SquareStatus;
import Model.board.SquareType;
import Model.dice.DiceRoll;
import Model.player.Piece;
import Model.player.PlayerColor;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Random;
import static org.junit.jupiter.api.Assertions.*;

class DiceMoveGeneratorTest {
    @Test
    void separatesCastleHomeSharedAndFinishedPiecesForAllColorsAndAllUltraRolls() {
        var routes = PlayerRouteFactory.createMedium();
        var generator = new MoveGenerator(routes);
        for (PlayerColor color : PlayerColor.values()) {
            Board board = Board.createMedium(new Random(42));
            PlayerRoute route = routes.get(color);
            Piece shared = new Piece(color, 1), home = new Piece(color, 2);
            Piece castle = new Piece(color, 3), finished = new Piece(color, 4);
            Position slot = boardCastleSlot(board, color);
            board.placePiece(shared, route.positions().get(20));
            board.placePiece(home, route.positions().get(112));
            board.placePiece(castle, slot);
            board.placePiece(finished, route.finish());
            var before = board.occupancy();
            for (int standard = 1; standard <= 6; standard++) {
                for (int special = 1; special <= 6; special++) {
                    int s = standard, distance = standard * (special - 1);
                    var moves = generator.generate(board, color, new DiceRoll(s, special, distance));
                    var sharedMove = moves.stream().filter(m -> m.piece().equals(shared)).findFirst();
                    assertEquals(distance > 0, sharedMove.isPresent());
                    sharedMove.ifPresent(m -> assertEquals(route.positions().subList(21, 21 + distance), m.path()));
                    var homeMove = moves.stream().filter(m -> m.piece().equals(home)).findFirst();
                    assertEquals(s <= 3, homeMove.isPresent(), "Home must use Standard and finish exactly");
                    homeMove.ifPresent(m -> assertEquals(route.positions().subList(113, 113 + s), m.path()));
                    var castleMove = moves.stream().filter(m -> m.piece().equals(castle)).findFirst();
                    assertEquals(s == 6, castleMove.isPresent());
                    castleMove.ifPresent(m -> assertEquals(List.of(route.start()), m.path()));
                    assertTrue(moves.stream().noneMatch(m -> m.piece().equals(finished)));
                }
            }
            assertEquals(before, board.occupancy());
        }
    }

    @Test
    void integerStandardOverloadProducesExactlyTheSameCandidatesAsStandardOnlyDiceRoll() {
        Board board = Board.createMedium(new Random(42));
        var routes = PlayerRouteFactory.createMedium();
        var generator = new MoveGenerator(routes);
        board.placePiece(new Piece(PlayerColor.GREEN, 1), routes.get(PlayerColor.GREEN).start());
        for (int face = 1; face <= 6; face++) {
            assertEquals(generator.generate(board, PlayerColor.GREEN, face),
                    generator.generate(board, PlayerColor.GREEN, new DiceRoll(face, 0, face)));
        }
    }

    @Test
    void excessiveDistanceCannotOverflowOrWalkBeyondFinishAndPathsRemainReadOnly() {
        Board board = Board.createMedium(new Random(42));
        var routes = PlayerRouteFactory.createMedium();
        var generator = new MoveGenerator(routes);
        board.placePiece(new Piece(PlayerColor.GREEN, 1), routes.get(PlayerColor.GREEN).start());
        assertTrue(generator.generate(board, PlayerColor.GREEN, new DiceRoll(1, 2, Integer.MAX_VALUE)).isEmpty());
        var move = generator.generate(board, PlayerColor.GREEN, new DiceRoll(6, 6, 30)).getFirst();
        assertThrows(UnsupportedOperationException.class, () -> move.path().clear());
        assertEquals(30, move.path().size());
    }

    @Test
    void diceOverloadRejectsMissingInputs() {
        var generator = new MoveGenerator(PlayerRouteFactory.createMedium());
        Board board = Board.createMedium(new Random(42));
        assertThrows(NullPointerException.class, () -> generator.generate(board, PlayerColor.GREEN, (DiceRoll) null));
        assertThrows(NullPointerException.class, () -> generator.generate(null, PlayerColor.GREEN, new DiceRoll(1, 2, 1)));
        assertThrows(NullPointerException.class, () -> generator.generate(board, null, new DiceRoll(1, 2, 1)));
    }

    private Position boardCastleSlot(Board board, PlayerColor color) {
        for (int row = 0; row < Board.STORAGE_SIZE; row++) {
            for (int column = 0; column < Board.STORAGE_SIZE; column++) {
                Square square = board.squareAt(new Position(row, column));
                if (square.type() == SquareType.CASTLE && square.status() == SquareStatus.ACTIVE
                        && square.associatedColor() == SquareColor.fromPlayerColor(color)) return square.position();
            }
        }
        throw new AssertionError("Missing Castle");
    }
}

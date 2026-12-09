package Model.game;

import Model.Difficulty;
import Model.board.Board;
import Model.board.PlayerRoute;
import Model.board.PlayerRouteFactory;
import Model.board.Position;
import Model.board.SquareType;
import Model.player.Piece;
import Model.player.Player;
import Model.player.PlayerColor;
import Model.question.StubQuestionBank;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Random;
import static org.junit.jupiter.api.Assertions.*;

class MediumGameTest {
    private final List<Player> players = List.of(new Player("Razi", PlayerColor.GREEN), new Player("Roman", PlayerColor.RED));

    private static Random firstPlayer() {
        return new Random() {
            @Override public int nextInt(int bound) { return 0; }
        };
    }

    private static long count(Board board, SquareType type) {
        long count = 0;
        for (int row = 0; row < Board.STORAGE_SIZE; row++) {
            for (int column = 0; column < Board.STORAGE_SIZE; column++) {
                if (board.squareAt(new Position(row, column)).type() == type) count++;
            }
        }
        return count;
    }

    /** PlayerRoute has no equals; compare each colour's positions. */
    private static void assertSameRoutes(java.util.Map<PlayerColor, PlayerRoute> expected,
                                         java.util.Map<PlayerColor, PlayerRoute> actual) {
        assertEquals(expected.keySet(), actual.keySet());
        for (PlayerColor colour : expected.keySet()) {
            assertEquals(expected.get(colour).positions(), actual.get(colour).positions(), colour.name());
        }
    }

    @Test
    void aMediumGameHasTheMediumBoardAndRoutes() {
        Game game = new Game(players, Difficulty.MEDIUM, new StubQuestionBank());
        assertEquals(Difficulty.MEDIUM, game.difficulty());
        assertSameRoutes(PlayerRouteFactory.createMedium(), game.routes());
        Board board = game.board();
        // Medium Starts at the outer corners and two Arrows per colour
        assertEquals(new Position(1, 1), board.startFor(PlayerColor.GREEN));
        assertEquals(new Position(17, 1), board.startFor(PlayerColor.RED));
        assertEquals(2, board.arrowsFor(PlayerColor.GREEN).size());
        // The Medium special squares the Model places
        assertEquals(8, count(board, SquareType.PROTECTED));
        assertEquals(6, count(board, SquareType.QUESTION));
        assertEquals(2, count(board, SquareType.SURPRISE));
        for (Player player : game.players()) {
            for (Piece piece : player.pieces()) {
                Position slot = board.occupancy().entrySet().stream()
                        .filter(entry -> entry.getValue().contains(piece)).findFirst().orElseThrow().getKey();
                assertEquals(SquareType.CASTLE, board.squareAt(slot).type());
            }
        }
    }

    @Test
    void anEasyGameKeepsTheEasyBoardAndRoutes() {
        Game game = new Game(players, Difficulty.EASY);
        assertSameRoutes(PlayerRouteFactory.createEasy(), game.routes());
        assertEquals(new Position(8, 3), game.board().startFor(PlayerColor.GREEN));
        assertEquals(1, game.board().arrowsFor(PlayerColor.GREEN).size());
        assertEquals(0, count(game.board(), SquareType.QUESTION));
    }

    @Test
    void aMediumGameRollsStandardAndBoostAndLeavesTheCastleOntoTheOuterStart() {
        Game game = new Game(players, Difficulty.MEDIUM, () -> 6, new Random(3), firstPlayer(),
                java.time.Clock.systemUTC(), System::nanoTime, new StubQuestionBank());
        Player green = game.turnManager().currentPlayer();
        assertEquals(PlayerColor.GREEN, green.color());
        TurnRoll roll = game.roll();
        assertEquals(6, roll.dice().standardRoll());
        assertTrue(roll.dice().hasSpecialDie(), "Medium rolls the Boost die too");
        assertFalse(game.legalMoves().isEmpty());
        Piece piece = green.pieces().getFirst();
        game.play(piece);
        assertTrue(game.board().piecesAt(new Position(1, 1)).contains(piece));
    }

    @Test
    void hardWithoutAQuestionBankIsStillRejected() {
        assertThrows(IllegalArgumentException.class, () -> new Game(players, Difficulty.HARD));
    }
}

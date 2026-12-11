package Model.game;

import Model.Difficulty;
import Model.board.PlayerRouteFactory;
import Model.board.Position;
import Model.board.SquareStatus;
import Model.board.SquareType;
import Model.player.Player;
import Model.player.PlayerColor;
import Model.question.StubQuestionBank;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Random;
import java.time.Clock;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class GameSupportedDifficultyTest {
    private final List<Player> players = List.of(new Player("Razi", PlayerColor.GREEN), new Player("Roman", PlayerColor.RED));

    @Test
    void allThreeDifficultiesAreSupported() {
        assertTrue(Game.isSupported(Difficulty.EASY));
        assertTrue(Game.isSupported(Difficulty.MEDIUM));
        assertTrue(Game.isSupported(Difficulty.HARD));
        assertThrows(NullPointerException.class, () -> Game.isSupported(null));
    }

    @Test
    void bankConstructorAcceptsSupportedDifficultiesAndRejectsUnsupportedOnes() {
        for (Difficulty difficulty : Difficulty.values()) {
            if (Game.isSupported(difficulty)) {
                assertEquals(difficulty, new Game(players, difficulty, new StubQuestionBank()).difficulty());
            } else {
                assertThrows(IllegalArgumentException.class, () -> new Game(players, difficulty, new StubQuestionBank()), difficulty.name());
            }
        }
    }

    @Test
    void supportedGamesBuildTheirOwnBoardAndAllFourMatchingRoutes() {
        for (Difficulty difficulty : List.of(Difficulty.EASY, Difficulty.MEDIUM, Difficulty.HARD)) {
            Game game = new Game(players, difficulty, () -> 6, () -> 2,
                    new Random(42), new Random(42), Clock.systemUTC(), () -> 0L,
                    new StubQuestionBank());
            var expectedRoutes = switch (difficulty) {
                case EASY -> PlayerRouteFactory.createEasy();
                case MEDIUM -> PlayerRouteFactory.createMedium();
                case HARD -> PlayerRouteFactory.createHard();
            };

            assertEquals(4, game.routes().size());
            for (PlayerColor color : PlayerColor.values()) {
                var route = game.routes().get(color);
                assertEquals(expectedRoutes.get(color).positions(), route.positions());
                assertEquals(SquareType.START, game.board().squareAt(route.start()).type());
                assertTrue(game.board().isActive(route.start()));
                for (Position position : route.positions()) {
                    assertTrue(game.board().isActive(position),
                            () -> difficulty + " route for " + color + " leaves the active board at " + position);
                }
            }

            // Medium's outer corner must exist only in Medium, not in an Easy fallback board.
            var outerCorner = game.board().squareAt(new Position(1, 1));
            assertEquals(difficulty == Difficulty.EASY ? SquareStatus.INACTIVE : SquareStatus.ACTIVE,
                    outerCorner.status());
            if (difficulty != Difficulty.HARD) {
                assertEquals(difficulty == Difficulty.EASY ? SquareType.EMPTY : SquareType.START,
                        outerCorner.type());
            } else {
                assertEquals(new Position(0, 0), game.board().startFor(PlayerColor.GREEN));
                assertNotEquals(SquareType.START, outerCorner.type());
            }
        }
    }

    @Test
    void hardPublicConstructorReadsItsBankOnce() {
        AtomicInteger bankReads = new AtomicInteger();
        Game game = new Game(players, Difficulty.HARD, () -> {
            bankReads.incrementAndGet();
            return new StubQuestionBank().allQuestions();
        });
        assertEquals(Difficulty.HARD, game.difficulty());
        assertEquals(1, bankReads.get());
    }

    @Test
    void hardStillRequiresABankForBothQuestionlessConstructors() {
        IllegalArgumentException defaultDice = assertThrows(IllegalArgumentException.class,
                () -> new Game(players, Difficulty.HARD));
        IllegalArgumentException controlledDice = assertThrows(IllegalArgumentException.class,
                () -> new Game(players, Difficulty.HARD, () -> 6,
                        new Random(42), new Random(42)));

        assertTrue(defaultDice.getMessage().contains("require a question bank"));
        assertTrue(controlledDice.getMessage().contains("require a question bank"));
    }
}

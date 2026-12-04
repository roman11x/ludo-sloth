package Model.game;

import Model.Difficulty;
import Model.board.Board;
import Model.board.PlayerRouteFactory;
import Model.board.Position;
import Model.board.Square;
import Model.board.SquareType;
import Model.dice.Die;
import Model.player.Piece;
import Model.player.Player;
import Model.player.PlayerColor;
import Model.question.Question;
import Model.question.QuestionBank;
import Model.question.QuestionDifficulty;

import org.junit.jupiter.api.Test;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class GameQuestionBankTest {
    /** Recognisable questions at every level, so the source of an announced question is unambiguous. */
    private static final List<Question> BANK_QUESTIONS = List.of(
            new Question("From the test bank: easy", List.of("A", "B", "C", "D"), 0, QuestionDifficulty.EASY),
            new Question("From the test bank: medium", List.of("A", "B", "C", "D"), 1, QuestionDifficulty.MEDIUM),
            new Question("From the test bank: hard", List.of("A", "B", "C", "D"), 2, QuestionDifficulty.HARD));
    private static final QuestionBank BANK = () -> BANK_QUESTIONS;
    private final List<Player> players = List.of(new Player("Razi", PlayerColor.GREEN), new Player("Roman", PlayerColor.RED));

    /** Seed and distance for a question of the requested level within six steps of Green's Start. */
    private record Layout(long seed, int steps) { }

    private static Layout boardWithQuestionNearGreenStart(QuestionDifficulty level) {
        List<Position> route = PlayerRouteFactory.createMedium().get(PlayerColor.GREEN).positions();
        for (long seed = 0; seed < 1000; seed++) {
            Board board = Board.createMedium(new Random(seed));
            for (int steps = 1; steps <= 6; steps++) {
                Square square = board.squareAt(route.get(steps));
                if (square.type() == SquareType.QUESTION && square.questionDifficulty() == level) {
                    return new Layout(seed, steps);
                }
            }
        }
        throw new AssertionError("No seed puts a " + level + " question near Green's Start");
    }

    @Test
    void mediumLandingsAskQuestionsFromTheBankThroughTheProductionConstructionChain() {
        for (QuestionDifficulty level : QuestionDifficulty.values()) {
            Layout layout = boardWithQuestionNearGreenStart(level);
            int[] standardRolls = {6, layout.steps()};
            AtomicInteger next = new AtomicInteger();
            Die standardDie = () -> standardRolls[next.getAndIncrement()];
            // The same bank constructor chain used by Setup's public constructor. Only random
            // sources and dice are controlled: Game itself creates the board, routes and picker.
            Game game = new Game(players, Difficulty.MEDIUM, standardDie, () -> 2,
                    new Random(layout.seed()), new Random() {
                        @Override public int nextInt(int bound) { return 0; }
                    }, Clock.systemUTC(), () -> 0L, BANK);
            List<Question> asked = new ArrayList<>();
            game.addListener(new GameListener() {
                @Override public void questionRequired(long effectId, Player player, Piece piece, Question question) {
                    assertEquals(effectId, game.pendingSquareEffect().orElseThrow().id());
                    asked.add(question);
                }
            });

            Piece piece = game.turnManager().currentPlayer().pieces().getFirst();
            game.roll();
            game.play(piece); // Standard 6 leaves the Castle and grants another roll.
            game.roll();
            game.play(piece); // Boost 2 makes the distance equal to the controlled Standard roll.

            Position landed = game.routes().get(PlayerColor.GREEN).positions().get(layout.steps());
            assertTrue(game.board().piecesAt(landed).contains(piece));
            assertEquals(List.of(BANK_QUESTIONS.get(level.ordinal())), asked);
            assertEquals(level, game.board().squareAt(landed).questionDifficulty());
            assertEquals(TurnPhase.WAITING_FOR_EFFECT, game.turnManager().phase());
        }
    }

    @Test
    void publicBankConstructorReadsTheSuppliedBankAndCreatesTheDifficultysOwnGame() {
        AtomicInteger bankReads = new AtomicInteger();
        QuestionBank bank = () -> { bankReads.incrementAndGet(); return BANK_QUESTIONS; };
        Game medium = new Game(players, Difficulty.MEDIUM, bank);
        assertEquals(1, bankReads.get(), "The public constructor used by Setup must use its bank");
        assertEquals(Difficulty.MEDIUM, medium.difficulty());
        assertEquals(PlayerRouteFactory.createMedium().get(PlayerColor.GREEN).positions(),
                medium.routes().get(PlayerColor.GREEN).positions());
        Game easy = new Game(players, Difficulty.EASY, bank);
        assertEquals(2, bankReads.get());
        assertEquals(PlayerRouteFactory.createEasy().get(PlayerColor.GREEN).positions(),
                easy.routes().get(PlayerColor.GREEN).positions());
    }

    @Test
    void mediumWithoutABankIsRejectedBeforeAQuestionCanFreezeTheGame() {
        assertThrows(IllegalArgumentException.class, () -> new Game(players, Difficulty.MEDIUM));
        assertThrows(IllegalArgumentException.class, () -> new Game(players, Difficulty.MEDIUM,
                () -> 6, new Random(42), new Random(42)));
        assertDoesNotThrow(() -> new Game(players));
        assertDoesNotThrow(() -> new Game(players, Difficulty.EASY));
    }

    @Test
    void mediumRequiresQuestionsForEveryLevelWhileEasyCanHaveAnEmptyBank() {
        assertThrows(NullPointerException.class, () -> new Game(players, Difficulty.MEDIUM, null));
        assertThrows(IllegalArgumentException.class,
                () -> new Game(players, Difficulty.MEDIUM, () -> List.of()));
        for (QuestionDifficulty missing : QuestionDifficulty.values()) {
            QuestionBank incomplete = () -> BANK_QUESTIONS.stream()
                    .filter(question -> question.difficulty() != missing).toList();
            IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                    () -> new Game(players, Difficulty.MEDIUM, incomplete));
            assertTrue(error.getMessage().contains(missing.name()));
        }
        assertDoesNotThrow(() -> new Game(players, Difficulty.EASY, () -> List.of()));
    }
}

package Model;

import org.junit.jupiter.api.Test;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class GameQuestionBankTest {
    /** One recognisable question per level, so an asked question can only have come from this bank. */
    private static final List<Question> BANK_QUESTIONS = List.of(
            new Question("From the test bank: easy", List.of("A", "B", "C", "D"), 0, QuestionDifficulty.EASY),
            new Question("From the test bank: medium", List.of("A", "B", "C", "D"), 1, QuestionDifficulty.MEDIUM),
            new Question("From the test bank: hard", List.of("A", "B", "C", "D"), 2, QuestionDifficulty.HARD));
    private static final QuestionBank BANK = () -> BANK_QUESTIONS;

    private final List<Player> players = List.of(new Player("Razi", PlayerColor.GREEN), new Player("Roman", PlayerColor.RED));

    /** A seeded Medium board with a question square 1–6 steps after Green's Start, and that distance. */
    private record Layout(Board board, int steps) { }

    private static Layout boardWithQuestionNearGreenStart() {
        List<Position> route = PlayerRouteFactory.createMedium().get(PlayerColor.GREEN).positions();
        for (long seed = 0; seed < 1000; seed++) {
            Board board = Board.createMedium(new Random(seed));
            for (int steps = 1; steps <= 6; steps++) {
                if (board.squareAt(route.get(steps)).type() == SquareType.QUESTION) {
                    return new Layout(board, steps);
                }
            }
        }
        throw new AssertionError("No seed puts a question square near Green's Start");
    }

    @Test
    void aMediumGameCreatedWithABankAsksItsQuestionsFromThatBank() {
        Layout layout = boardWithQuestionNearGreenStart();
        int[] standardRolls = {6, layout.steps()};
        AtomicInteger next = new AtomicInteger();
        Die standardDie = () -> standardRolls[next.getAndIncrement()];
        // The same wiring as Game(players, difficulty, bank): the game's own picker over the given bank
        Game game = new Game(players, Difficulty.MEDIUM, standardDie, () -> 2,
                new Random() { @Override public int nextInt(int bound) { return 0; } },
                layout.board(), PlayerRouteFactory.createMedium(), Clock.systemUTC(), () -> 0L,
                new UltraBoostStrategy(standardDie, new UltraBoostDie()), new QuestionPicker(BANK));
        List<Question> asked = new ArrayList<>();
        game.addListener(new GameListener() {
            @Override public void questionRequired(long effectId, Player player, Piece piece, Question question) {
                asked.add(question);
            }
        });

        Player green = game.turnManager().currentPlayer();
        Piece piece = green.pieces().getFirst();
        game.roll();                // Standard 6: leave the Castle onto the Start, then roll again
        game.play(piece);
        game.roll();                // Standard n, Boost 2: n steps onto the question square
        game.play(piece);

        Position landed = PlayerRouteFactory.createMedium().get(PlayerColor.GREEN).positions().get(layout.steps());
        QuestionDifficulty level = layout.board().squareAt(landed).questionDifficulty();
        assertEquals(1, asked.size(), "Landing on a question square asks one question");
        assertTrue(BANK_QUESTIONS.contains(asked.getFirst()), "The question comes from the game's bank");
        assertEquals(level, asked.getFirst().difficulty(), "It matches the square's level");
    }

    @Test
    void aGameCreatedWithABankIsTheDifficultysOwnGame() {
        Game medium = new Game(players, Difficulty.MEDIUM, BANK);
        assertEquals(Difficulty.MEDIUM, medium.difficulty());
        assertEquals(PlayerRouteFactory.createMedium().get(PlayerColor.GREEN).positions(),
                medium.routes().get(PlayerColor.GREEN).positions());
        Game easy = new Game(players, Difficulty.EASY, BANK);
        assertEquals(PlayerRouteFactory.createEasy().get(PlayerColor.GREEN).positions(),
                easy.routes().get(PlayerColor.GREEN).positions());
    }
}

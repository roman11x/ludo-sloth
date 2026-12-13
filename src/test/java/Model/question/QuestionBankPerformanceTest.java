package Model.question;

import Model.Difficulty;
import Model.game.Game;
import Model.player.Player;
import Model.player.PlayerColor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.function.LongSupplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * PER-005 with 1,000 complete questions: loading the encrypted bank, and Medium and Hard games
 * picking questions, all stay within PER-001's 1-second completion limit.
 */
class QuestionBankPerformanceTest {
    private static final int QUESTIONS = 1_000;
    private static final int RUNS = 7;
    private static final long LIMIT_MS = 1_000;

    @Test
    void loadingAThousandQuestionBankTakesLessThanOneSecond(@TempDir Path tempDir) throws IOException {
        Path bankFile = tempDir.resolve("Ludo Sloth").resolve("questions.enc");
        LargeQuestionBank.write(bankFile, QUESTIONS);
        EncryptedQuestionBank first = new EncryptedQuestionBank(bankFile);
        assertFalse(first.wasRestored(), "the test bank must load, not be replaced by the factory bank");
        assertEquals(QUESTIONS, first.allQuestions().size());

        long median = medianMillis("PER-005 load bank of " + QUESTIONS, () -> {
            try {
                return new EncryptedQuestionBank(bankFile).allQuestions().size();
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        });
        assertTrue(median < LIMIT_MS, "median load took " + median + " ms");
    }

    @Test
    void mediumAndHardGamesStartAndPickQuestionsFromAThousandQuickly() {
        QuestionBank bank = () -> LargeQuestionBank.questions(QUESTIONS);
        List<Question> snapshot = bank.allQuestions();
        QuestionBank fixed = () -> snapshot;
        List<Player> players = List.of(new Player("Maya", PlayerColor.RED), new Player("Daniel", PlayerColor.GREEN));
        for (Difficulty difficulty : List.of(Difficulty.MEDIUM, Difficulty.HARD)) {
            long median = medianMillis("PER-005 create " + difficulty + " game with " + QUESTIONS + " questions",
                    () -> new Game(players, difficulty, fixed).players().size());
            assertTrue(median < LIMIT_MS, difficulty + " game creation took " + median + " ms");
        }

        // What a game does on every question square: one pick of the landed level. 3,000 picks
        // run through every question of each level three times, refills included.
        QuestionPicker picker = new QuestionPicker(fixed);
        long start = System.nanoTime();
        for (int pick = 0; pick < 3 * QUESTIONS; pick++) {
            assertNotNull(picker.pickQuestion(QuestionDifficulty.values()[pick % 3]));
        }
        double perPickMs = (System.nanoTime() - start) / 1e6 / (3 * QUESTIONS);
        System.out.printf("PER-005 pick one question from %d: %.4f ms per pick%n", QUESTIONS, perPickMs);
        assertTrue(perPickMs < 200, "one pick took " + perPickMs + " ms");
    }

    /** Runs {@code work} once unmeasured, then {@value #RUNS} times; prints the times and returns the median. */
    static long medianMillis(String label, LongSupplier work) {
        work.getAsLong();
        long[] millis = new long[RUNS];
        for (int run = 0; run < RUNS; run++) {
            long start = System.nanoTime();
            work.getAsLong();
            millis[run] = (System.nanoTime() - start) / 1_000_000;
        }
        long[] sorted = millis.clone();
        Arrays.sort(sorted);
        long median = sorted[RUNS / 2];
        System.out.println(label + ", ms per run: " + Arrays.toString(millis) + ", median " + median);
        return median;
    }
}

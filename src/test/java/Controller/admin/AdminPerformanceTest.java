package Controller.admin;

import Model.question.LargeQuestionBank;
import Model.question.Question;
import Model.question.admin.QuestionBankAdmin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntFunction;

import static org.junit.jupiter.api.Assertions.*;

/**
 * PER-001 and PER-005 for Question Administration with 1,000 complete questions: preparing the
 * question list and every saving action (add, edit, delete, password change, each written to the
 * encrypted file) finish within 1 second. Uses a bank file in a temporary folder only.
 */
class AdminPerformanceTest {
    private static final int QUESTIONS = 1_000;
    private static final int RUNS = 7;
    private static final long LIMIT_MS = 1_000;

    @Test
    void listAndEverySaveStayWithinOneSecondWithAThousandQuestions(@TempDir Path tempDir) throws IOException {
        Path bankFile = tempDir.resolve("Ludo Sloth").resolve("questions.enc");
        LargeQuestionBank.write(bankFile, QUESTIONS);
        BankController bankController = new BankController(bankFile);
        assertFalse(bankController.loadingFailed());
        assertFalse(bankController.wasRestored());
        QuestionBankAdmin admin = bankController.getAdminBank();
        assertEquals(QUESTIONS, admin.allQuestions().size());

        long list = median("list rows", run ->
                AdminController.questionRows(admin.allQuestions()).total() == admin.allQuestions().size() ? null : "wrong");
        long add = median("add", run -> AdminController.addQuestion(admin, "Performance question added in run " + run + "?",
                List.of("First " + run, "Second " + run, "Third " + run, "Fourth " + run), 1, "Medium"));
        long edit = median("edit", run -> {
            Question original = admin.allQuestions().get(run);
            return AdminController.editQuestion(admin, original, original.text() + " (edited)",
                    original.answers(), original.correctIndex(), "Hard");
        });
        long delete = median("delete", run -> AdminController.deleteQuestion(admin, admin.allQuestions().get(100 + run)));
        long password = median("password change", run ->
                AdminController.changePassword(admin, "New-Password-" + run, "New-Password-" + run));

        for (long millis : new long[]{list, add, edit, delete, password}) {
            assertTrue(millis < LIMIT_MS, "an admin action took " + millis + " ms (median)");
        }
        assertTrue(admin.validatePassword("New-Password-" + RUNS), "the last password change was saved");
    }

    /**
     * Runs {@code action} once unmeasured, then {@value #RUNS} times; each run must succeed
     * (return {@code null}). Prints the times and returns the median.
     */
    private static long median(String label, IntFunction<String> action) {
        assertNull(action.apply(0), label + " failed");
        long[] millis = new long[RUNS];
        for (int run = 0; run < RUNS; run++) {
            long start = System.nanoTime();
            String error = action.apply(run + 1);
            millis[run] = (System.nanoTime() - start) / 1_000_000;
            assertNull(error, label + " failed");
        }
        long[] sorted = millis.clone();
        Arrays.sort(sorted);
        System.out.println("PER-005 admin " + label + " with " + QUESTIONS + " questions, ms per run: "
                + Arrays.toString(millis) + ", median " + sorted[RUNS / 2]);
        return sorted[RUNS / 2];
    }
}

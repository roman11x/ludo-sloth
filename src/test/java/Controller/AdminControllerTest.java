package Controller;

import Model.question.Question;
import Model.question.QuestionDifficulty;
import Model.question.admin.InMemoryBankAdmin;
import Model.question.admin.QuestionBankAdmin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AdminControllerTest {
    private static final String PASSWORD = "Secret-123";

    private static Question question(String text, int correctIndex, QuestionDifficulty difficulty) {
        return new Question(text, List.of("A " + text, "B " + text, "C " + text, "D " + text),
                correctIndex, difficulty);
    }

    private static QuestionBankAdmin bank() {
        return new InMemoryBankAdmin(List.of(question("q1", 0, QuestionDifficulty.EASY)), PASSWORD);
    }

    @Test
    void acceptsOnlyTheExactPassword() {
        QuestionBankAdmin bank = bank();
        assertEquals(AdminController.LoginOutcome.ACCEPTED, AdminController.checkPassword(bank, PASSWORD));
        assertEquals(AdminController.LoginOutcome.WRONG, AdminController.checkPassword(bank, "secret-123"));
        assertEquals(AdminController.LoginOutcome.WRONG, AdminController.checkPassword(bank, PASSWORD + " "));
        assertEquals(AdminController.LoginOutcome.WRONG, AdminController.checkPassword(bank, "   "));
    }

    @Test
    void emptyEntryIsReportedWithoutCheckingTheBank() {
        QuestionBankAdmin bank = bank();
        assertEquals(AdminController.LoginOutcome.EMPTY, AdminController.checkPassword(bank, ""));
        assertEquals(AdminController.LoginOutcome.EMPTY, AdminController.checkPassword(bank, null));
    }

    @Test
    void failureMessagesRevealNothingAboutThePassword(@TempDir Path tempDir) {
        String realPassword = "Sloth-Tree-Claws-2026!";
        QuestionBankAdmin bank = new BankController(tempDir.resolve("Ludo Sloth").resolve("question.enc"))
                .getAdminBank();
        assertNull(AdminController.loginFailureMessage(bank, realPassword), "the factory password logs in");

        List<String> wrongAttempts = List.of("guess-1", "sloth-tree-claws-2026!", "Sloth-Tree-Claws-2026",
                "Sloth-Tree-Claws-2026!!", " Sloth-Tree-Claws-2026!", "Sloth", "Tree-Claws", "2026!");
        for (String attempt : wrongAttempts) {
            String message = AdminController.loginFailureMessage(bank, attempt);
            assertNotNull(message, "rejected: " + attempt);
            assertEquals(AdminController.WRONG_PASSWORD_MESSAGE, message, "the same text for every wrong attempt");
            String shown = message.toLowerCase();
            assertFalse(shown.contains(attempt.toLowerCase().strip()), "entered password shown: " + attempt);
            assertFalse(shown.contains(realPassword.toLowerCase()), "real password shown");
            for (String part : realPassword.toLowerCase().split("[^a-z0-9]+")) {
                assertFalse(shown.contains(part), "part of the real password shown: " + part);
            }
        }
    }

    @Test
    void rowsKeepBankOrderAndShowDifficultyNameAndNumberedCorrectAnswer() {
        List<Question> questions = List.of(
                question("first", 2, QuestionDifficulty.HARD),
                question("second", 0, QuestionDifficulty.EASY),
                question("third", 3, QuestionDifficulty.MEDIUM));
        AdminController.QuestionRows rows = AdminController.questionRows(questions);
        assertEquals(List.of("first", "second", "third"), rows.texts());
        assertEquals(List.of("Hard", "Easy", "Medium"), rows.difficulties());
        assertEquals(List.of("3. C first", "1. A second", "4. D third"), rows.correctAnswers());
        assertEquals(3, rows.total());
        assertEquals(1, rows.easy());
        assertEquals(1, rows.medium());
        assertEquals(1, rows.hard());
    }

    @Test
    void countsAThousandQuestionsPerDifficulty() {
        List<Question> questions = new ArrayList<>();
        QuestionDifficulty[] levels = QuestionDifficulty.values();
        for (int i = 0; i < 1000; i++) {
            questions.add(question("question " + i, i % 4, levels[i % levels.length]));
        }
        AdminController.QuestionRows rows = AdminController.questionRows(questions);
        assertEquals(1000, rows.total());
        assertEquals(334, rows.easy());
        assertEquals(333, rows.medium());
        assertEquals(333, rows.hard());
        assertEquals(1000, rows.correctAnswers().size());
    }

    @Test
    void factoryBankListsThirtyQuestionsWithEveryDifficulty(@TempDir Path tempDir) {
        BankController bankController = new BankController(tempDir.resolve("Ludo Sloth").resolve("question.enc"));
        assertFalse(bankController.loadingFailed());
        QuestionBankAdmin admin = bankController.getAdminBank();
        AdminController.QuestionRows rows = AdminController.questionRows(admin.allQuestions());
        assertEquals(30, rows.total());
        assertEquals(30, rows.easy() + rows.medium() + rows.hard());
        assertTrue(rows.easy() > 0 && rows.medium() > 0 && rows.hard() > 0);
        assertEquals(AdminController.LoginOutcome.WRONG, AdminController.checkPassword(admin, "not the password"));
    }
}

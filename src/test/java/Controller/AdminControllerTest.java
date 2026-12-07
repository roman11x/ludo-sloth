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
    void failureMessagesRevealNothingAboutThePassword() {
        for (String message : List.of(AdminController.WRONG_PASSWORD_MESSAGE, AdminController.EMPTY_PASSWORD_MESSAGE)) {
            assertFalse(message.contains(PASSWORD));
            assertFalse(message.matches(".*\\d.*"), "no length or character hints: " + message);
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

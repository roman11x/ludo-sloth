package Controller.admin;

import Model.question.Question;
import Model.question.QuestionDifficulty;
import Model.question.admin.DuplicateQuestionException;
import Model.question.admin.InMemoryBankAdmin;
import Model.question.admin.InvalidPasswordChangeException;
import Model.question.admin.QuestionBankAdmin;
import Model.question.admin.QuestionMinimumException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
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
    void factoryBankListsFortyQuestionsWithEveryDifficulty(@TempDir Path tempDir) {
        BankController bankController = new BankController(tempDir.resolve("Ludo Sloth").resolve("question.enc"));
        assertFalse(bankController.loadingFailed());
        QuestionBankAdmin admin = bankController.getAdminBank();
        AdminController.QuestionRows rows = AdminController.questionRows(admin.allQuestions());
        assertEquals(40, rows.total());
        assertEquals(40, rows.easy() + rows.medium() + rows.hard());
        assertTrue(rows.easy() > 0 && rows.medium() > 0 && rows.hard() > 0);
        assertEquals(AdminController.LoginOutcome.WRONG, AdminController.checkPassword(admin, "not the password"));
    }

    private static QuestionBankAdmin bankWith(int easy, int medium, int hard) {
        List<Question> list = new ArrayList<>();
        for (int i = 0; i < easy; i++) {
            list.add(question("easy " + i, 0, QuestionDifficulty.EASY));
        }
        for (int i = 0; i < medium; i++) {
            list.add(question("medium " + i, 1, QuestionDifficulty.MEDIUM));
        }
        for (int i = 0; i < hard; i++) {
            list.add(question("hard " + i, 2, QuestionDifficulty.HARD));
        }
        return new InMemoryBankAdmin(list, PASSWORD);
    }

    @Test
    void addsValidQuestionAndUpdatesBank() {
        QuestionBankAdmin bank = bankWith(10, 10, 10);
        String error = AdminController.addQuestion(bank, "  What is Ludo?  ",
                List.of("  A board game ", "A card game", "A sport", "A song"), 0, "Easy");
        assertNull(error);
        assertEquals(31, bank.allQuestions().size());
        Question added = bank.allQuestions().get(30);
        assertEquals("What is Ludo?", added.text());
        assertEquals(List.of("A board game", "A card game", "A sport", "A song"), added.answers());
        assertEquals(0, added.correctIndex());
        assertEquals(QuestionDifficulty.EASY, added.difficulty());
    }

    @Test
    void rejectsInvalidQuestionInputOnAdd() {
        QuestionBankAdmin bank = bankWith(10, 10, 10);
        List<String> validChoices = List.of("One", "Two", "Three", "Four");

        assertNotNull(AdminController.addQuestion(bank, "   ", validChoices, 0, "Easy"));
        assertNotNull(AdminController.addQuestion(bank, null, validChoices, 0, "Easy"));
        assertNotNull(AdminController.addQuestion(bank, "Valid?", List.of("One", "", "Three", "Four"), 0, "Easy"));
        assertNotNull(AdminController.addQuestion(bank, "Valid?", List.of("One", "one", "Three", "Four"), 0, "Easy"));
        assertNotNull(AdminController.addQuestion(bank, "Valid?", validChoices, -1, "Easy"));
        assertNotNull(AdminController.addQuestion(bank, "Valid?", validChoices, 4, "Easy"));
        assertNotNull(AdminController.addQuestion(bank, "Valid?", validChoices, 0, null));
        assertNotNull(AdminController.addQuestion(bank, "Valid?", validChoices, 0, "Expert"));
        assertEquals(30, bank.allQuestions().size(), "invalid additions must not change the bank");
    }

    @Test
    void rejectsDuplicateQuestionOnAdd() {
        QuestionBankAdmin bank = bankWith(10, 10, 10);
        Question existing = bank.allQuestions().get(0);
        String error = AdminController.addQuestion(bank, existing.text(), existing.answers(),
                existing.correctIndex(), "Easy");
        assertNotNull(error);
        assertTrue(error.toLowerCase().contains("already exists"));
        assertEquals(30, bank.allQuestions().size());
    }

    @Test
    void editsQuestionAndPreservesOrder() {
        QuestionBankAdmin bank = bankWith(10, 10, 10);
        Question original = bank.allQuestions().get(2);
        String error = AdminController.editQuestion(bank, original, "Updated question",
                List.of("Alpha", "Beta", "Gamma", "Delta"), 3, "Hard");
        assertNull(error);
        assertEquals(30, bank.allQuestions().size());
        Question replaced = bank.allQuestions().get(2);
        assertEquals("Updated question", replaced.text());
        assertEquals(3, replaced.correctIndex());
        assertEquals(QuestionDifficulty.HARD, replaced.difficulty());
    }

    @Test
    void rejectsEditThatDuplicatesAnotherQuestion() {
        QuestionBankAdmin bank = bankWith(10, 10, 10);
        Question first = bank.allQuestions().get(0);
        Question second = bank.allQuestions().get(1);
        String error = AdminController.editQuestion(bank, first, second.text(), second.answers(),
                second.correctIndex(), "Easy");
        assertNotNull(error);
        assertTrue(error.toLowerCase().contains("already exists"));
        assertEquals(first, bank.allQuestions().get(0));
    }

    @Test
    void rejectsEditThatRemovesLastQuestionOfADifficulty() {
        QuestionBankAdmin bank = bankWith(15, 14, 1);
        Question onlyHard = bank.allQuestions().stream()
                .filter(q -> q.difficulty() == QuestionDifficulty.HARD)
                .findFirst()
                .orElseThrow();
        String error = AdminController.editQuestion(bank, onlyHard, onlyHard.text(), onlyHard.answers(),
                onlyHard.correctIndex(), "Easy");
        assertNotNull(error);
        assertTrue(error.toLowerCase().contains("difficulty"));
        assertEquals(1, bank.allQuestions().stream().filter(q -> q.difficulty() == QuestionDifficulty.HARD).count());
    }

    @Test
    void deletesQuestionWhenMinimumsStillHold() {
        QuestionBankAdmin bank = bankWith(11, 10, 10);
        Question toDelete = bank.allQuestions().get(0);
        assertNull(AdminController.deleteQuestion(bank, toDelete));
        assertEquals(30, bank.allQuestions().size());
        assertFalse(bank.allQuestions().contains(toDelete));
    }

    @Test
    void rejectsDeleteWhenAtThirtyQuestionMinimum() {
        QuestionBankAdmin bank = bankWith(10, 10, 10);
        Question toDelete = bank.allQuestions().get(0);
        String error = AdminController.deleteQuestion(bank, toDelete);
        assertNotNull(error);
        assertTrue(error.contains("30"));
        assertEquals(30, bank.allQuestions().size());
        assertTrue(bank.allQuestions().contains(toDelete));
    }

    @Test
    void rejectsDeleteWhenLastQuestionOfADifficulty() {
        QuestionBankAdmin bank = bankWith(15, 15, 1);
        Question onlyHard = bank.allQuestions().stream()
                .filter(q -> q.difficulty() == QuestionDifficulty.HARD)
                .findFirst()
                .orElseThrow();
        String error = AdminController.deleteQuestion(bank, onlyHard);
        assertNotNull(error);
        assertTrue(error.toLowerCase().contains("difficulty"));
        assertEquals(31, bank.allQuestions().size());
        assertTrue(bank.allQuestions().contains(onlyHard));
    }

    @Test
    void changesPasswordWhenMatchingAndNonEmpty() {
        QuestionBankAdmin bank = bank();
        assertNull(AdminController.changePassword(bank, "New-Secret-456", "New-Secret-456"));
        assertEquals(AdminController.LoginOutcome.ACCEPTED, AdminController.checkPassword(bank, "New-Secret-456"));
        assertEquals(AdminController.LoginOutcome.WRONG, AdminController.checkPassword(bank, PASSWORD));
    }

    @Test
    void rejectsEmptyOrMismatchingPasswordWithoutRevealingIt() {
        QuestionBankAdmin bank = bank();
        String emptyErr = AdminController.changePassword(bank, "", "");
        assertNotNull(emptyErr);
        String blankErr = AdminController.changePassword(bank, "   ", "   ");
        assertNotNull(blankErr);
        String nullErr = AdminController.changePassword(bank, null, "New-Pass-1");
        assertNotNull(nullErr);
        assertFalse(nullErr.contains("New-Pass-1"));

        String mismatchErr = AdminController.changePassword(bank, "First-Secret-9", "Second-Secret-8");
        assertNotNull(mismatchErr);
        assertFalse(mismatchErr.contains("First-Secret-9"));
        assertFalse(mismatchErr.contains("Second-Secret-8"));
        assertFalse(mismatchErr.contains(PASSWORD));
        assertEquals(AdminController.LoginOutcome.ACCEPTED, AdminController.checkPassword(bank, PASSWORD));
    }

    @Test
    void reportsSaveFailureWithoutMutatingBank() {
        Question existing = question("stored", 0, QuestionDifficulty.EASY);
        QuestionBankAdmin failingBank = new QuestionBankAdmin() {
            @Override
            public boolean validatePassword(String password) {
                return PASSWORD.equals(password);
            }

            @Override
            public List<Question> allQuestions() {
                return List.of(existing);
            }

            @Override
            public void addQuestion(Question question) throws DuplicateQuestionException, IOException {
                throw new IOException("disk full");
            }

            @Override
            public void editQuestion(Question originalQuestion, Question newQuestion)
                    throws DuplicateQuestionException, QuestionMinimumException, IOException {
                throw new IOException("disk full");
            }

            @Override
            public void deleteQuestion(Question question) throws QuestionMinimumException, IOException {
                throw new IOException("disk full");
            }

            @Override
            public void changePassword(String newPassword, String newPasswordConfirmation)
                    throws InvalidPasswordChangeException, IOException {
                throw new IOException("disk full");
            }
        };

        assertEquals(AdminController.SAVE_FAILED_MESSAGE,
                AdminController.addQuestion(failingBank, "New?", List.of("A", "B", "C", "D"), 0, "Easy"));
        assertEquals(AdminController.SAVE_FAILED_MESSAGE,
                AdminController.editQuestion(failingBank, existing, "Edited?", List.of("A", "B", "C", "D"), 1, "Easy"));
        assertEquals(AdminController.SAVE_FAILED_MESSAGE,
                AdminController.deleteQuestion(failingBank, existing));
        String passwordErr = AdminController.changePassword(failingBank, "Fresh-Pass-99", "Fresh-Pass-99");
        assertEquals(AdminController.PASSWORD_SAVE_FAILED_MESSAGE, passwordErr);
        assertFalse(passwordErr.contains("Fresh-Pass-99"));
        assertEquals(List.of(existing), failingBank.allQuestions());
    }
}

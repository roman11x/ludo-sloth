package Model.question.admin;

import Model.question.EncryptedQuestionBank;
import Model.question.Question;
import Model.question.QuestionDifficulty;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class PersistentBankAdminTest {
    private static final int MINIMUM_QUESTIONS = 30;
    private static final String TAB = "\t";
    private static final String LINE_BREAK = "\n";
    private static final String CARRIAGE_RETURN = "\r";

    @TempDir
    Path tempDir;

    private Path bankFile;
    private EncryptedQuestionBank questionBank;
    private PersistentBankAdmin adminBank;

    @BeforeEach
    void setUp() throws IOException {
        bankFile = tempDir.resolve("questions.tst");
        questionBank = new EncryptedQuestionBank(bankFile);
        adminBank = new PersistentBankAdmin(questionBank);
    }

    private EncryptedQuestionBank reopenExistingBank() throws IOException {
        assertTrue(Files.isRegularFile(bankFile), "The bank file should still exist");
        var reloaded = new EncryptedQuestionBank(bankFile);
        assertFalse(reloaded.wasRestored(), "The bank should reopen without factory restoration");
        return reloaded;
    }

    private void assertQuestionsUnchanged(List<Question> before) throws IOException {
        assertEquals(before, questionBank.allQuestions());
        assertEquals(before, reopenExistingBank().allQuestions());
    }

    private void assertPasswordUnchanged(String before) throws IOException {
        assertEquals(before, questionBank.adminPassword());
        assertEquals(before, reopenExistingBank().adminPassword());
    }

    @Test
    void rejectsWrongPasswordAndAcceptsCurrentPassword() {
        var enteredPassword = "wrongPassword";
        assertFalse(adminBank.validatePassword(enteredPassword));
        assertTrue(adminBank.validatePassword(questionBank.adminPassword()));
    }

    @Test
    void adminQuestionListMatchesTheBank() {
        var bankList = questionBank.allQuestions();
        var adminList = adminBank.allQuestions();
        assertEquals(bankList, adminList);
    }

    @Test
    void adminAdditionPersists() throws IOException, DuplicateQuestionException {
        var newQuestion = new Question("New Question",
                List.of("Option 1", "Option 2", "Option 3", "Option 4"),
                2,
                QuestionDifficulty.HARD
        );
        var expectedQuestions = new ArrayList<>(questionBank.allQuestions());
        expectedQuestions.add(newQuestion);

        adminBank.addQuestion(newQuestion);

        var reloaded = new EncryptedQuestionBank(bankFile);

        assertEquals(expectedQuestions, questionBank.allQuestions());
        assertEquals(expectedQuestions, reloaded.allQuestions());
    }

    @Test
    void addingDuplicateQuestionIsRejected() throws IOException {
        var originalList = questionBank.allQuestions();
        var duplicateQuestion = originalList.get(0);

        var exception = assertThrows(DuplicateQuestionException.class,
                () -> adminBank.addQuestion(duplicateQuestion));
        assertEquals("This question already exists in the question bank.", exception.getMessage());
        assertQuestionsUnchanged(originalList);
    }

    @Test
    void adminEditPersists() throws IOException, DuplicateQuestionException, QuestionMinimumException {
        var newQuestion = new Question(
                "Question",
                List.of("Answer1", "Answer2", "Answer3", "Answer4"),
                3,
                QuestionDifficulty.MEDIUM
        );
        int originalIndex = 12;
        var originalQuestion = questionBank.allQuestions().get(originalIndex);

        adminBank.editQuestion(originalQuestion, newQuestion);
        var reloaded = new EncryptedQuestionBank(bankFile);

        assertEquals(newQuestion, questionBank.allQuestions().get(originalIndex));
        assertEquals(newQuestion, reloaded.allQuestions().get(originalIndex));
    }

    @Test
    void duplicateEditIsRejected() throws IOException {
        var originalList = questionBank.allQuestions();
        var duplicateQuestion = originalList.get(29);
        var originalQuestion = originalList.get(22);

        var exception = assertThrows(DuplicateQuestionException.class,
                () -> adminBank.editQuestion(originalQuestion, duplicateQuestion));
        assertEquals("This question already exists in the question bank.", exception.getMessage());
        assertQuestionsUnchanged(originalList);
    }

    @Test
    void editLessThanMinimumDifficultyIsRejected()
            throws IOException, DuplicateQuestionException, QuestionMinimumException {
        var hardQuestions = adminBank.allQuestions().stream()
                .filter(question -> question.difficulty() == QuestionDifficulty.HARD)
                .toList();
        var lastHardQuestion = hardQuestions.getLast();
        for (var question : hardQuestions.subList(0, hardQuestions.size() - 1)) {
            var easyQuestion = new Question(question.text(), question.answers(),
                    question.correctIndex(), QuestionDifficulty.EASY);
            adminBank.editQuestion(question, easyQuestion);
        }

        var newQuestion = new Question("Question",
                List.of("A", "B", "C", "D"),
                1,
                QuestionDifficulty.EASY
        );
        var beforeEdit = adminBank.allQuestions();
        var exception = assertThrows(QuestionMinimumException.class,
                () -> adminBank.editQuestion(lastHardQuestion, newQuestion));
        assertEquals("Change rejected because it would leave a difficulty level with no questions.",
                exception.getMessage());
        assertQuestionsUnchanged(beforeEdit);
    }

    @Test
    void editingAbsentQuestionIsRejected() throws IOException {
        var absentQuestion = new Question("Question",
                List.of("A", "B", "C", "D"),
                1,
                QuestionDifficulty.EASY
        );
        var editedQuestion = new Question("Question",
                List.of("A1", "A2", "C2", "D2"),
                1,
                QuestionDifficulty.MEDIUM
        );
        var originalList = questionBank.allQuestions();
        var e = assertThrows(IllegalArgumentException.class,
                () -> adminBank.editQuestion(absentQuestion, editedQuestion));
        assertEquals("The question is not in the bank", e.getMessage());
        assertQuestionsUnchanged(originalList);
    }

    @Test
    void adminDeletionPersists() throws IOException, QuestionMinimumException, DuplicateQuestionException {
        var question = new Question("Question", // add a question in case the bank has 30 questions
                List.of("A", "B", "C", "D"),
                1,
                QuestionDifficulty.EASY
        );
        adminBank.addQuestion(question);

        var beforeDeletion = questionBank.allQuestions();
        var expectedList = new ArrayList<>(beforeDeletion);
        var deletedQuestion = beforeDeletion.get(25);
        expectedList.remove(deletedQuestion);

        adminBank.deleteQuestion(deletedQuestion);

        var reloaded = new EncryptedQuestionBank(bankFile);

        assertEquals(expectedList, questionBank.allQuestions());
        assertEquals(expectedList, reloaded.allQuestions());
    }

    @Test
    void rejectsDeleteIfMinimumQuestions() throws IOException, QuestionMinimumException {
        while (questionBank.allQuestions().size() > MINIMUM_QUESTIONS) {
            var questionToDelete = questionBank.allQuestions().getLast();
            adminBank.deleteQuestion(questionToDelete);
        }

        var beforeDeletion = questionBank.allQuestions();
        var questionToBeDeleted = beforeDeletion.getLast();

        var exception = assertThrows(QuestionMinimumException.class,
                () -> adminBank.deleteQuestion(questionToBeDeleted));
        assertEquals("Deletion rejected because the question bank would have fewer than 30 questions.",
                exception.getMessage());
        assertQuestionsUnchanged(beforeDeletion);
    }

    @Test
    void rejectsDeleteIfMinimumDifficulty() throws IOException, DuplicateQuestionException, QuestionMinimumException {
        adminBank.addQuestion(new Question("Extra easy question for the deletion test",
                List.of("A", "B", "C", "D"), 0, QuestionDifficulty.EASY)); // add a question in case the bank has 30 questions

        var hardQuestionsWithOneMissing = questionBank.allQuestions().stream()
                .filter(question -> question.difficulty() == QuestionDifficulty.HARD)
                .skip(1)
                .toList();
        for (var question : hardQuestionsWithOneMissing) {
            var easyQuestion = new Question(question.text(),
                    question.answers(),
                    question.correctIndex(),
                    QuestionDifficulty.EASY);

            adminBank.editQuestion(question, easyQuestion);
        }
        var beforeDeletion = questionBank.allQuestions();
        var hardQuestion = beforeDeletion.stream()
                .filter(question -> question.difficulty() == QuestionDifficulty.HARD)
                .findFirst()
                .orElseThrow();
        var exception = assertThrows(QuestionMinimumException.class,
                () -> adminBank.deleteQuestion(hardQuestion));
        assertEquals("Change rejected because it would leave a difficulty level with no questions.",
                exception.getMessage());
        assertQuestionsUnchanged(beforeDeletion);
    }

    @Test
    void rejectsDeletingAbsentQuestion() throws IOException {
        var absentQuestion = new Question("What is the capital of France?",
                List.of("Paris", "London", "Berlin", "Boston"),
                0,
                QuestionDifficulty.EASY
        );
        var beforeDeletion = questionBank.allQuestions();
        var e = assertThrows(IllegalArgumentException.class, () -> adminBank.deleteQuestion(absentQuestion));
        assertEquals("The question is not in the bank", e.getMessage());
        assertQuestionsUnchanged(beforeDeletion);
    }

    @Test
    void validPasswordChangePersists() throws IOException, InvalidPasswordChangeException {
        var newPassword = "NewPassword";
        var passwordConfirmation = "NewPassword";
        adminBank.changePassword(newPassword, passwordConfirmation);
        var reloaded = new EncryptedQuestionBank(bankFile);

        assertEquals(newPassword, questionBank.adminPassword());
        assertEquals(newPassword, reloaded.adminPassword());
    }

    @Test
    void rejectsBlankPasswordChange() throws IOException {
        var oldPassword = questionBank.adminPassword();
        var exception = assertThrows(InvalidPasswordChangeException.class,
                () -> adminBank.changePassword("   ", "   "));
        assertEquals("The password cannot be empty.", exception.getMessage());
        assertPasswordUnchanged(oldPassword);
    }

    @Test
    void rejectsPasswordChangeWithLineBreak() throws IOException {
        var oldPassword = questionBank.adminPassword();
        var newPassword = oldPassword + LINE_BREAK;
        var passwordConfirmation = oldPassword + LINE_BREAK;
        var exception = assertThrows(InvalidPasswordChangeException.class,
                () -> adminBank.changePassword(newPassword, passwordConfirmation));
        assertEquals("The password cannot contain line breaks or tabs.", exception.getMessage());
        assertPasswordUnchanged(oldPassword);
    }

    @Test
    void rejectsPasswordChangeWithTabs() throws IOException {
        var oldPassword = questionBank.adminPassword();
        var newPassword = oldPassword + TAB;
        var passwordConfirmation = oldPassword + TAB;
        var exception = assertThrows(InvalidPasswordChangeException.class,
                () -> adminBank.changePassword(newPassword, passwordConfirmation));
        assertEquals("The password cannot contain line breaks or tabs.", exception.getMessage());
        assertPasswordUnchanged(oldPassword);
    }

    @Test
    void rejectsPasswordChangeWithCarriageReturn() throws IOException {
        var oldPassword = questionBank.adminPassword();
        var newPassword = oldPassword + CARRIAGE_RETURN;
        var passwordConfirmation = oldPassword + CARRIAGE_RETURN;
        var exception = assertThrows(InvalidPasswordChangeException.class,
                () -> adminBank.changePassword(newPassword, passwordConfirmation));
        assertEquals("The password cannot contain line breaks or tabs.", exception.getMessage());
        assertPasswordUnchanged(oldPassword);
    }

    @Test
    void mismatchPasswordChangeIsRejected() throws IOException {
        var oldPassword = questionBank.adminPassword();
        var newPassword = oldPassword + "new";
        var passwordConfirmation = oldPassword + "mismatch";
        var exception = assertThrows(InvalidPasswordChangeException.class,
                () -> adminBank.changePassword(newPassword, passwordConfirmation));
        assertEquals("The new password entries don't match.", exception.getMessage());
        assertPasswordUnchanged(oldPassword);
    }

}



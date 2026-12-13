package Model.question;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class EncryptedQuestionBankTest {
    private static final int QUESTION_COUNT = 30;


    void setupQuestionsFile(Path tempDir) throws IOException {
        Path bankFile = tempDir.resolve("questions.enc");
        new EncryptedQuestionBank(bankFile);
    }

    @Test
    void missingFileIsCreated(@TempDir Path tempDir) throws IOException {
        Path bankFile = tempDir.resolve("Ludo Sloth").resolve("questions.enc");
        var bank = new EncryptedQuestionBank(bankFile);
        assertTrue(Files.exists(bankFile));
        assertFalse(bank.wasRestored());
        assertEquals(QUESTION_COUNT, bank.allQuestions().size());
    }

    @Test
    void correctExistingFileDoesNotCauseRestoration(@TempDir Path tempDir) throws IOException {
        setupQuestionsFile(tempDir);
        Path bankFile = tempDir.resolve("questions.enc");
        var bank = new EncryptedQuestionBank(bankFile);
        assertFalse(bank.wasRestored());
        assertEquals(QUESTION_COUNT, bank.allQuestions().size());
    }

    @Test
    void tamperingCausesFactoryRestoration(@TempDir Path tempDir) throws IOException {
        setupQuestionsFile(tempDir);
        Path bankFile = tempDir.resolve("questions.enc");
        var fileBytes = Files.readAllBytes(bankFile);
        fileBytes[12]++;
        Files.write(bankFile, fileBytes);
        var bank = new EncryptedQuestionBank(bankFile);
        assertTrue(bank.wasRestored());
        assertEquals(QUESTION_COUNT, bank.allQuestions().size());
    }

    @Test
    void savedContentsLoadBack(@TempDir Path tempDir) throws IOException {
        Path bankFile = tempDir.resolve("questions.enc");
        var bank = new EncryptedQuestionBank(bankFile);
        var expectedContents = contentsWithAddedQuestion(bank, "newPassword");

        bank.saveContents(expectedContents);
        var reloaded = new EncryptedQuestionBank(bankFile);
        assertEquals(expectedContents.questions(), reloaded.allQuestions());
        assertEquals(expectedContents.password(), reloaded.adminPassword());
        assertFalse(reloaded.wasRestored());
    }

    @Test
    void savingUpdatesCurrentBank(@TempDir Path tempDir) throws IOException {
        Path bankFile = tempDir.resolve("questions.enc");
        var bank = new EncryptedQuestionBank(bankFile);
        var expectedContents = contentsWithAddedQuestion(bank, "New Password");

        bank.saveContents(expectedContents);
        assertEquals(expectedContents.questions(), bank.allQuestions());
        assertEquals(expectedContents.password(), bank.adminPassword());
    }

    private static QuestionBankFormat.BankContents contentsWithAddedQuestion(EncryptedQuestionBank bank,
                                                                             String password) {
        var currentQuestions = new ArrayList<>(bank.allQuestions());
        var newQuestion = new Question(
                "Question4",
                List.of("A", "B", "C", "D"),
                1,
                QuestionDifficulty.EASY
        );
        currentQuestions.add(newQuestion);
        return new QuestionBankFormat.BankContents(password, currentQuestions);
    }
}

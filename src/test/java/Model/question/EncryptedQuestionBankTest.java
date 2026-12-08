package Model.question;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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
}

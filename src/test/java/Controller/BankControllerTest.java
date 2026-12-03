package Controller;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

public class BankControllerTest {
    @Test
    void bankLoadsCorrectly(@TempDir Path tempDir) {
        Path bankPath = tempDir.resolve("Ludo Sloth").resolve("question.enc");
        BankController bankController = new BankController(bankPath);
        assertFalse(bankController.loadingFailed());
    }

    @Test
    void bankFailsToLoad(@TempDir Path tempDir) throws IOException {
        Path bankPath = tempDir.resolve("Ludo Sloth").resolve("question.enc");
        Files.createDirectories(bankPath);
        BankController bankController = new BankController(bankPath);
        assertTrue(bankController.loadingFailed());
        assertFalse(bankController.wasRestored());
    }

}

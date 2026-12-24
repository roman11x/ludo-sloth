package Controller.admin;

import Model.question.Question;
import Model.question.QuestionDifficulty;
import Model.question.admin.DuplicateQuestionException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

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

    @Test
    void adminChangesReachGameplayAndTheFile(@TempDir Path tempDir) throws DuplicateQuestionException, IOException {
        Path bankPath = tempDir.resolve("Ludo Sloth").resolve("question.enc");
        BankController bankController = new BankController(bankPath);
        var questionBank = bankController.getBank();
        var adminBank = bankController.getAdminBank();

        var originalList = questionBank.allQuestions();


        var question = new Question(
                "New Question",
                List.of("Answer 1", "Answer 2", "Answer 3", "Answer 4"),
                2,
                QuestionDifficulty.MEDIUM
        );

        var expectedList = new ArrayList<>(originalList);
        expectedList.add(question);

        adminBank.addQuestion(question);

        var reopenedController = new BankController(bankPath);
        var secondQuestionBank = reopenedController.getBank();

        assertEquals(expectedList, questionBank.allQuestions());
        assertEquals(expectedList, secondQuestionBank.allQuestions());

    }

}

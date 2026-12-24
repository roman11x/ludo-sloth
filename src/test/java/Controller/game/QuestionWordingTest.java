package Controller.game;

import Model.question.Question;
import Model.question.QuestionDifficulty;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class QuestionWordingTest {

    @Test
    void oneStepSaysSquareAndMoreStepsSaySquares() {
        assertEquals("Move forward 1 square, subject to movement rules.", SquareEffectController.nextStep(true, 1));
        assertEquals("Move backward 1 square, subject to movement rules.", SquareEffectController.nextStep(false, 1));
        assertEquals("Move forward 2 squares, subject to movement rules.", SquareEffectController.nextStep(true, 2));
        assertEquals("Move backward 3 squares, subject to movement rules.", SquareEffectController.nextStep(false, 3));
    }

    @Test
    void theDialogShowsTheLevelAsTheBoardNamesIt() {
        for (QuestionDifficulty level : QuestionDifficulty.values()) {
            Question question = new Question("Q?", List.of("A", "B", "C", "D"), 0, level);
            String word = SquareEffectDialogs.levelWord(question);
            assertEquals(BoardSquares.levelWord(level), word);
        }
        assertEquals("Easy", SquareEffectDialogs.levelWord(new Question("Q?", List.of("A", "B", "C", "D"), 0, QuestionDifficulty.EASY)));
        assertEquals("Medium", SquareEffectDialogs.levelWord(new Question("Q?", List.of("A", "B", "C", "D"), 0, QuestionDifficulty.MEDIUM)));
        assertEquals("Hard", SquareEffectDialogs.levelWord(new Question("Q?", List.of("A", "B", "C", "D"), 0, QuestionDifficulty.HARD)));
    }
}

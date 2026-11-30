package Model;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EncryptedQuestionBankTest {


    @Test
    void testLineParser() {
        var correctQuestion = "Question\tA\tB\tC\tD\t1\tEASY";
        var expectedQuestion = new Question(
                "Question",
                List.of("A", "B", "C", "D"),
                1,
                QuestionDifficulty.EASY
        );
        assertEquals(expectedQuestion, EncryptedQuestionBank.parseLine(correctQuestion));
    }

    @Test
    void lessThanSevenPiecesIsInvalid() {
        var invalidQuestion = "Question\tA\tB\tC\tD\t1";
        assertThrows(IllegalArgumentException.class, () -> EncryptedQuestionBank.parseLine(invalidQuestion));
    }

    @Test
    void moreThanSevenPiecesIsInvalid() {
        var invalidQuestion = "Question\tA\tB\tC\tD\t1\tEASY\tExtra";
        assertThrows(IllegalArgumentException.class, () -> EncryptedQuestionBank.parseLine(invalidQuestion));
    }

    @Test
    void invalidIndexIsRejected() {
        var invalidQuestion = "Question\tA\tB\tC\tD\tABCD\tEASY";
        assertThrows(IllegalArgumentException.class, () -> EncryptedQuestionBank.parseLine(invalidQuestion));
    }

    @Test
    void invalidDifficultyIsRejected() {
        var invalidQuestion = "Question\tA\tB\tC\tD\t1\tINVALID";
        assertThrows(IllegalArgumentException.class, () -> EncryptedQuestionBank.parseLine(invalidQuestion));
    }
}

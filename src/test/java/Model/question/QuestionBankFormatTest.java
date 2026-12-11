package Model.question;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class QuestionBankFormatTest {
    @Test
    void testLineParser() {
        var correctQuestion = "Question\tA\tB\tC\tD\t1\tEASY";
        var expectedQuestion = new Question(
                "Question",
                List.of("A", "B", "C", "D"),
                1,
                QuestionDifficulty.EASY
        );
        assertEquals(expectedQuestion, QuestionBankFormat.parseLine(correctQuestion));
    }

    @Test
    void lessThanSevenPiecesIsInvalid() {
        var invalidQuestion = "Question\tA\tB\tC\tD\t1";
        assertThrows(IllegalArgumentException.class, () -> QuestionBankFormat.parseLine(invalidQuestion));
    }

    @Test
    void moreThanSevenPiecesIsInvalid() {
        var invalidQuestion = "Question\tA\tB\tC\tD\t1\tEASY\tExtra";
        assertThrows(IllegalArgumentException.class, () -> QuestionBankFormat.parseLine(invalidQuestion));
    }

    @Test
    void invalidIndexIsRejected() {
        var invalidQuestion = "Question\tA\tB\tC\tD\tABCD\tEASY";
        assertThrows(IllegalArgumentException.class, () -> QuestionBankFormat.parseLine(invalidQuestion));
    }

    @Test
    void invalidDifficultyIsRejected() {
        var invalidQuestion = "Question\tA\tB\tC\tD\t1\tINVALID";
        assertThrows(IllegalArgumentException.class, () -> QuestionBankFormat.parseLine(invalidQuestion));
    }

    @Test
    void formatsQuestionAsTabSeparatedLine() {
        var question = new Question(
                "Question",
                List.of("A", "B", "C", "D"),
                0,
                QuestionDifficulty.MEDIUM
        );
        var expectedLine = "Question\tA\tB\tC\tD\t0\tMEDIUM";
        assertEquals(expectedLine, QuestionBankFormat.formatLine(question));
    }

    @Test
    void parsingFormattedLineRestoresQuestion() {
        var question = new Question(
                "Question",
                List.of("A", "B", "C", "D"),
                3,
                QuestionDifficulty.HARD
        );
        var formattedLine = QuestionBankFormat.formatLine(question);
        var parsedQuestion = QuestionBankFormat.parseLine(formattedLine);
        assertEquals(question, parsedQuestion);
    }

    @Test
    void formatsContents() {
        var passwordText = "password";
        var questionText = "Question\tA\tB\tC\tD\t1\tEASY\n"
                + "Question2\tA1\tB1\tC1\tD1\t3\tHARD";
        var expectedText = passwordText + "\n" + questionText;

        var question = new Question("Question",
                List.of("A", "B", "C", "D"),
                1,
                QuestionDifficulty.EASY);
        var question2 = new Question("Question2",
                List.of("A1", "B1", "C1", "D1"),
                3,
                QuestionDifficulty.HARD);
        var contents = new QuestionBankFormat.BankContents(passwordText, List.of(question, question2));
        var formattedText = QuestionBankFormat.formatContents(contents);

        assertEquals(expectedText, formattedText);
    }

    @Test
    void passingFormattedLinesRestoresQuestion() {
        var password = "password";
        var questions = List.of(new Question("Question",
                        List.of("A", "B", "C", "D"),
                        1,
                        QuestionDifficulty.EASY),
                new Question("Question2",
                        List.of("A1", "B1", "C1", "D1"),
                        2,
                        QuestionDifficulty.MEDIUM));
        var expectedContents = new QuestionBankFormat.BankContents(password, questions);

        var formattedContents = QuestionBankFormat.formatContents(expectedContents);
        var formattedLines = formattedContents.lines().toList();
        var parsedContent = QuestionBankFormat.readContents(formattedLines);
        assertEquals(expectedContents, parsedContent);
    }


}

package Model.question;

import java.util.List;
import java.util.Locale;

/**
 * One multiple-choice question: its text, exactly four distinct answers, the index of the correct
 * one and its difficulty (DATA-002).
 * The question text and each answer must be free of tabs and line breaks because the question bank
 * uses them to separate fields and questions.
 *
 * @param text         the question text, not blank
 * @param answers      the four answer choices, in display order
 * @param correctIndex index of the correct answer in {@code answers}, 0 to 3 (zero-based, so the
 *                     screen's choice "1" is index 0)
 * @param difficulty   how far a right or wrong answer moves the piece
 */
public record Question(String text,
                       List<String> answers,
                       int correctIndex,
                       QuestionDifficulty difficulty) {

    private static final int ANSWER_COUNT = 4;
    private static final int MIN_INDEX = 0; // Minimum valid index for correct answer

    /**
     * Creates a question with the specified text, answer options, correct answer index, and difficulty.
     * The question text and each answer option must be nonblank and contain no tabs or line breaks.
     * The answer options are defensively copied into an unmodifiable list.
     *
     * @param text         the question text
     * @param answers      the answer options
     * @param correctIndex the index of the correct answer
     * @param difficulty   the question difficulty
     * @throws IllegalArgumentException if the question text or any answer option is null, blank, or
     *                                  contains a tab or line break, the difficulty is null, the answer
     *                                  list is null or does not contain exactly four distinct options,
     *                                  or the correct answer index is outside the allowed range
     */
    public Question {
        validateQuestionText(text);
        validateQuestionDifficulty(difficulty);
        answers = List.copyOf(validateAnswers(answers));
        validateCorrectIndex(correctIndex);
    }


    /**
     * Validates that the question text is nonblank and contains no tabs or line breaks.
     *
     * @param text the question text to validate
     * @throws IllegalArgumentException if the question text is null, blank, or contains a tab or line break
     */
    private static void validateQuestionText(String text) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("Question text cannot be null or blank");
        }
        validateNoTabsOrLineBreaks(text, "Question text");
    }

    /**
     * Validates that the question difficulty is not null.
     *
     * @param difficulty the question difficulty to validate
     * @throws IllegalArgumentException if the question difficulty is null
     */
    private static void validateQuestionDifficulty(QuestionDifficulty difficulty) {
        if (difficulty == null) {
            throw new IllegalArgumentException("Question difficulty cannot be null");
        }
    }

    /**
     * Validates that the answer list has the required number of options, that the options are distinct
     * after normalization, and that each option is nonblank and contains no tabs or line breaks.
     *
     * @param answers the answer options to validate
     * @return the validated answer options
     * @throws IllegalArgumentException if the answer list is null or has the wrong number of options,
     *                                  any option is null, blank, or contains a tab or line break,
     *                                  or the options are not distinct after normalization
     */
    private static List<String> validateAnswers(List<String> answers) {
        if (answers == null) {
            throw new IllegalArgumentException("Answers cannot be null");
        }
        if (answers.size() != ANSWER_COUNT) {
            throw new IllegalArgumentException("Answers must contain exactly " + ANSWER_COUNT + " options" +
                    ", " + "but " + answers.size() + " were provided");
        }

        for (int i = 0; i < answers.size(); i++) {
            var answer = answers.get(i);

            if (answer == null || answer.isBlank()) {
                throw new IllegalArgumentException("Answers cannot contain null or blank options");
            }
            validateNoTabsOrLineBreaks(answer, "Answer " + (i + 1));
        }

        if (!hasDistinctAnswers(answers)) {
            throw new IllegalArgumentException("Answers must be distinct");
        }

        return answers;

    }

    /**
     * Validates that the correct answer index is within the allowed answer index range.
     *
     * @param correctIndex the correct answer index to validate
     * @throws IllegalArgumentException if the correct answer index is less than the minimum index or
     *                                  greater than or equal to the required answer count
     */
    private static void validateCorrectIndex(int correctIndex) {
        if (correctIndex < MIN_INDEX || correctIndex >= ANSWER_COUNT) {
            throw new IllegalArgumentException("Correct index must be between "
                    + MIN_INDEX + "," + " and " + (ANSWER_COUNT - 1)
                    + " but got " + correctIndex);
        }
    }

    /**
     * Determines whether all provided answers are distinct after stripping surrounding whitespace
     * and comparing them case-insensitively.
     *
     * @param answers the answer options to check
     * @return true if all normalized answers are distinct; false otherwise
     */
    private static boolean hasDistinctAnswers(List<String> answers) {
        return answers.stream()
                .map(answer -> answer.toLowerCase(Locale.ROOT))
                .map(String::strip)
                .distinct()
                .count() == answers.size();
    }

    /**
     * Rejects horizontal tabs ({@code \t}), line feeds ({@code \n}), and carriage returns ({@code \r}).
     *
     * @param text  the non-null text to validate
     * @param field the field name to include in the error message
     * @throws IllegalArgumentException if the text contains a tab or line break
     */
    private static void validateNoTabsOrLineBreaks(String text, String field) {
        if (text.contains("\n") || text.contains("\t") || text.contains("\r")) {
            throw new IllegalArgumentException(field + " must not contain tabs or line breaks");
        }
    }
}

package Model.question.admin;

/**
 * Thrown when a deletion or difficulty edit is rejected because it would leave the question
 * bank with fewer than 30 questions in total or no questions at a difficulty level.
 * <p>
 * SRS: ADM-007 (reject deletions and difficulty edits that break DATA-003 and report the
 * rejection) and DATA-003 (at least 30 questions, and at least one per difficulty, at all times).
 */
public class QuestionMinimumException extends QuestionBankAdminException {
    /**
     * Creates an exception with a message explaining why the operation was rejected.
     *
     * @param message the detail message returned by {@link #getMessage()}
     */
    private QuestionMinimumException(String message) {
        super(message);
    }

    /**
     * {@return an exception for a deletion that would leave fewer than 30 questions in total}
     */
    public static QuestionMinimumException notEnoughQuestions() {
        return new QuestionMinimumException(
                "Deletion rejected because the question bank would have fewer than 30 questions.");
    }

    /**
     * {@return an exception for a change that would leave a difficulty level with no questions}
     */
    public static QuestionMinimumException notEnoughQuestionsAtEachDifficulty() {
        return new QuestionMinimumException(
                "Change rejected because it would leave a difficulty level with no questions.");
    }
}

package Model.question.admin;

/**
 * Base class for exceptions raised by question bank administration operations,
 * such as editing questions or changing the administrator password.
 * <p>
 * SRS 3.2.9 (Question Bank Administration): the screens report each rejection to the
 * administrator (ADM-007, ADM-008).
 */
public abstract class QuestionBankAdminException extends Exception {
    /**
     * Creates an exception with a message describing the failure.
     *
     * @param message the detail message returned by {@link #getMessage()}
     */
    protected QuestionBankAdminException(String message) {
        super(message);
    }
}

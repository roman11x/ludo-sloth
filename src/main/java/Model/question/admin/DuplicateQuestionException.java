package Model.question.admin;

/**
 * Thrown when adding or editing a question would duplicate another question in the bank.
 * <p>
 * Not an SRS requirement: a team decision (07/12) so that edit and delete can identify a
 * question by its contents.
 */
public class DuplicateQuestionException extends QuestionBankAdminException {
    public DuplicateQuestionException() {
        super("This question already exists in the question bank.");
    }
}

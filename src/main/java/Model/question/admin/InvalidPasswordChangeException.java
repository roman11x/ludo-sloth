package Model.question.admin;

/**
 * Thrown when either new administrator password entry is blank or contains
 * a tab, line feed, or carriage return, or when the entries differ.
 * <p>
 * SRS: ADM-008 (the new password must be entered twice, matching and nonempty).
 */
public class InvalidPasswordChangeException extends QuestionBankAdminException {
    private InvalidPasswordChangeException(String message) {
        super(message);
    }

    /**
     * {@return an exception indicating that either new password entry is blank}
     */
    public static InvalidPasswordChangeException emptyPassword() {
        return new InvalidPasswordChangeException("The password cannot be empty.");
    }

    /**
     * {@return an exception indicating that the new password entries do not match}
     */
    public static InvalidPasswordChangeException passwordMismatch() {
        return new InvalidPasswordChangeException("The new password entries don't match.");
    }

    /**
     * {@return an exception indicating that either new password entry contains a tab, line feed,
     * or carriage return}
     */
    public static InvalidPasswordChangeException invalidPasswordCharacters() {
        return new InvalidPasswordChangeException("The password cannot contain line breaks or tabs.");
    }
}

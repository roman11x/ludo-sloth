package Model.question.admin;

/**
 * Thrown when an administrator attempts to change a password using invalid
 * password change details.
 * <p>
 * Indicates that the new password entries do not match or that the new password
 * is empty.
 * <p>
 * SRS: ADM-008 (the new password must be entered twice, matching and nonempty).
 */
public class InvalidPasswordChangeException extends QuestionBankAdminException {
    private InvalidPasswordChangeException(String message) {
        super(message);
    }

    /**
     * {@return an exception indicating that the new password is empty}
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
}

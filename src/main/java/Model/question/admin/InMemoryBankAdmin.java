package Model.question.admin;

import Model.question.Question;

import java.util.ArrayList;
import java.util.List;

/**
 * In-memory implementation of {@link QuestionBankAdmin} for developing and testing the
 * administration controller while the encrypted admin backend is being developed.
 * Question and password changes are validated by {@link AdminBankValidator} and stored
 * for the lifetime of this instance.
 * <p>
 * SRS 3.2.9 (Question Bank Administration). Nothing is written to disk, so changes are lost when
 * the application closes; persisting successful changes (ADM-006) and storing the password in
 * the encrypted file (SEC-002) come with the encrypted implementation.
 */
public class InMemoryBankAdmin implements QuestionBankAdmin {
    private final List<Question> questions;
    private String password;

    /**
     * Creates a bank with a copy of the supplied questions and an initial administrator password.
     * The constructor trusts the caller to supply an already validated, nonblank password.
     *
     * @param questions the initial questions, copied in list order
     * @param password  the initial administrator password
     */
    public InMemoryBankAdmin(List<Question> questions, String password) {
        this.questions = new ArrayList<>(questions);
        this.password = password;
    }

    /**
     * Checks the supplied password against the current in-memory administrator password.
     * <p>
     * SRS: ADM-001 (administration only after the correct password) and ADM-002 (a wrong
     * password returns {@code false} so the controller can report it and offer retry or Main Menu).
     *
     * @param enteredPassword the password to check
     * @return {@code true} if the supplied password matches, otherwise {@code false}
     */
    @Override
    public boolean validatePassword(String enteredPassword) {
        return password.equals(enteredPassword);
    }

    /**
     * Returns a snapshot of the current questions in list order.
     * <p>
     * SRS: ADM-004 (the administrator can view the questions).
     *
     * @return a non-null, unmodifiable list of the current questions
     */
    @Override
    public List<Question> allQuestions() {
        return List.copyOf(questions);
    }

    /**
     * Appends a question to the in-memory bank.
     * <p>
     * SRS: ADM-006 (add questions). Rejecting duplicates is a team decision.
     *
     * @param question the question to add
     * @throws DuplicateQuestionException if the bank already contains an equal question
     */
    @Override
    public void addQuestion(Question question) throws DuplicateQuestionException {
        AdminBankValidator.checkAddedQuestion(this.questions, question);
        questions.add(question);
    }

    /**
     * Replaces an existing question at its current position in the list.
     * <p>
     * SRS: ADM-006 (edit questions) and ADM-007 (reject a difficulty edit that would break DATA-003).
     *
     * @param originalQuestion the question to replace, identified by its contents
     * @param newQuestion      the replacement question
     * @throws DuplicateQuestionException if the replacement matches another question in the bank
     * @throws QuestionMinimumException   if the edit would leave a difficulty level with no questions
     * @throws IllegalArgumentException   if the original question is absent from the bank
     */
    @Override
    public void editQuestion(Question originalQuestion, Question newQuestion)
            throws DuplicateQuestionException, QuestionMinimumException, IllegalArgumentException {
        AdminBankValidator.checkEditedQuestion(this.questions, originalQuestion, newQuestion);
        questions.set(questions.indexOf(originalQuestion), newQuestion);
    }

    /**
     * Removes the question matching the supplied contents from the in-memory bank.
     * <p>
     * SRS: ADM-006 (delete questions) and ADM-007 (reject a deletion that would break DATA-003).
     *
     * @param question the question to remove
     * @throws QuestionMinimumException if the deletion would leave fewer than 30 questions in total
     *                                  or leave a difficulty level with no questions
     * @throws IllegalArgumentException if the question is absent from the bank
     */
    @Override
    public void deleteQuestion(Question question) throws QuestionMinimumException, IllegalArgumentException {
        AdminBankValidator.checkDeleteQuestion(this.questions, question);
        questions.remove(question);
    }

    /**
     * Updates the in-memory administrator password after validating both entries.
     * <p>
     * SRS: ADM-008 (two matching, nonempty entries).
     *
     * @param newPassword             the first entry of the new password
     * @param newPasswordConfirmation the second entry of the new password
     * @throws InvalidPasswordChangeException if either entry is blank or contains a tab, line feed,
     *                                        or carriage return, or if the entries differ
     */
    @Override
    public void changePassword(String newPassword, String newPasswordConfirmation) throws InvalidPasswordChangeException {
        AdminBankValidator.checkChangePassword(newPassword, newPasswordConfirmation);
        this.password = newPassword;
    }
}

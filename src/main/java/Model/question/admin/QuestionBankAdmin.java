package Model.question.admin;

import Model.question.Question;

import java.io.IOException;
import java.util.List;

/**
 * Defines the question bank operations used by the administration controller.
 * The controller uses this contract to check the administrator password, list questions,
 * and save changes to the bank or its password.
 * <p>
 * If constructing a {@link Question} from add or edit form data throws
 * {@link IllegalArgumentException}, the controller reports the invalid input to the
 * administrator (ADM-005).
 * <p>
 * The bank must retain at least 30 questions in total and at least one question at each
 * difficulty level (DATA-003). A deletion or difficulty edit that would violate either
 * minimum is rejected before the change is applied so the controller can report the reason
 * to the administrator (ADM-007).
 */
public interface QuestionBankAdmin {
    /**
     * Checks the supplied password against the current administrator password.
     * <p>
     * SRS: ADM-001 (administration only after the correct password) and ADM-002 (a wrong
     * password is denied without revealing the password; the failure is reported with retry
     * or Main Menu).
     *
     * @param password the password entered on the administration screen
     * @return {@code true} if the passwords match, otherwise {@code false}
     */
    boolean validatePassword(String password);

    /**
     * Returns all questions currently in the bank.
     * <p>
     * SRS: ADM-004 (the administrator can view the questions).
     *
     * @return an unmodifiable, non-null list containing all questions in this question bank
     */
    List<Question> allQuestions();

    /**
     * Adds a question to the bank and saves the updated bank.
     * <p>
     * SRS: ADM-006 (add questions and persist successful changes). Rejecting duplicates is a
     * team decision, not an SRS requirement.
     *
     * @param question the question to add
     * @throws DuplicateQuestionException if the question already exists in the bank
     * @throws IOException                if the updated question bank cannot be saved
     */
    void addQuestion(Question question) throws DuplicateQuestionException, IOException;

    /**
     * Replaces an existing question, identified by its original contents, and saves the updated bank.
     * <p>
     * SRS: ADM-006 (edit questions and persist successful changes) and ADM-007 (reject a
     * difficulty edit that would break DATA-003 and report it).
     *
     * @param originalQuestion the question to replace
     * @param newQuestion      the replacement question
     * @throws DuplicateQuestionException if the replacement matches another question in the bank
     * @throws QuestionMinimumException   if the edit would leave a difficulty level with no questions
     * @throws IllegalArgumentException   if the original question does not exist in the bank
     * @throws IOException                if the updated question bank cannot be saved
     */
    void editQuestion(Question originalQuestion, Question newQuestion) throws
            DuplicateQuestionException, QuestionMinimumException, IllegalArgumentException, IOException;

    /**
     * Removes the question matching the supplied contents and saves the updated bank.
     * <p>
     * SRS: ADM-006 (delete questions and persist successful changes) and ADM-007 (reject a
     * deletion that would break DATA-003 and report it).
     *
     * @param question the question to remove
     * @throws QuestionMinimumException if deletion would leave fewer than 30 questions in total
     *                                  or leave a difficulty level with no questions
     * @throws IllegalArgumentException if the question does not exist in the bank
     * @throws IOException              if the updated question bank cannot be saved
     */
    void deleteQuestion(Question question) throws
            QuestionMinimumException, IllegalArgumentException, IOException;

    /**
     * Validates both new password entries and saves the new administrator password.
     * <p>
     * SRS: ADM-008 (two matching, nonempty entries; the password is saved in the question-bank
     * file) and SEC-002 (the password is stored only in the encrypted file).
     *
     * @param newPassword             the first entry of the new password
     * @param newPasswordConfirmation the second entry of the new password
     * @throws InvalidPasswordChangeException if either entry is blank or contains a tab, line feed,
     *                                        or carriage return, or if the entries differ
     * @throws IOException                    if the new password cannot be saved
     */
    void changePassword(String newPassword, String newPasswordConfirmation) throws
            InvalidPasswordChangeException, IOException;

}

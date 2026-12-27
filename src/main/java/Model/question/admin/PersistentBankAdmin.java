package Model.question.admin;

import Model.question.EncryptedQuestionBank;
import Model.question.Question;
import Model.question.QuestionBankFormat;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Implements {@link QuestionBankAdmin} for the player's {@link EncryptedQuestionBank}
 * (SRS 3.2.9, Question Bank Administration). Each change is checked by
 * {@link AdminBankValidator} before saving. The bank updates its in-memory contents
 * after writing the encrypted file (SEC-002).
 */
public class PersistentBankAdmin implements QuestionBankAdmin {
    private final EncryptedQuestionBank bank;

    /**
     * Creates an administrator for an already loaded question bank.
     *
     * @param bank the bank whose questions and administrator password this instance manages
     * @throws NullPointerException if the bank is null
     */
    public PersistentBankAdmin(EncryptedQuestionBank bank) {
        this.bank = Objects.requireNonNull(bank);
    }

    /**
     * Checks the entered password against the bank's current administrator password
     * (ADM-001, ADM-002).
     *
     * @param enteredPassword the password to check
     * @return {@code true} if the passwords match, otherwise {@code false}
     */
    @Override
    public boolean validatePassword(String enteredPassword) {
        return bank.adminPassword().equals(enteredPassword);
    }

    /**
     * Returns the current questions in file order for the administration screen (ADM-004).
     *
     * @return a non-null, unmodifiable snapshot of the bank's questions
     */
    @Override
    public List<Question> allQuestions() {
        return bank.allQuestions();
    }

    /**
     * Appends a question and saves the updated bank (ADM-006).
     * Rejecting duplicate questions is a team decision.
     *
     * @param question the question to add
     * @throws DuplicateQuestionException if the bank already contains an equal question
     * @throws IOException                if the updated bank cannot be saved
     */
    @Override
    public void addQuestion(Question question) throws DuplicateQuestionException, IOException {
        var questions = new ArrayList<>(bank.allQuestions());
        AdminBankValidator.checkAddedQuestion(questions, question);
        questions.add(question);
        saveQuestions(questions);
    }

    /**
     * Replaces a question at its current position and saves the updated bank (ADM-006).
     * A difficulty change must leave at least one question at the original difficulty
     * (ADM-007, DATA-003).
     *
     * @param originalQuestion the question to replace, identified by its contents
     * @param newQuestion      the replacement question
     * @throws DuplicateQuestionException if the replacement matches another question in the bank
     * @throws QuestionMinimumException   if the edit would leave a difficulty with no questions
     * @throws IllegalArgumentException   if the original question is absent from the bank
     * @throws IOException                if the updated bank cannot be saved
     */
    @Override
    public void editQuestion(Question originalQuestion, Question newQuestion) throws DuplicateQuestionException, QuestionMinimumException, IllegalArgumentException, IOException {
        var questions = new ArrayList<>(bank.allQuestions());
        AdminBankValidator.checkEditedQuestion(questions, originalQuestion, newQuestion);
        for (int i = 0; i < questions.size(); i++) {
            if (questions.get(i).equals(originalQuestion)) {
                questions.set(i, newQuestion);
                break;
            }
        }
        saveQuestions(questions);
    }

    /**
     * Removes the matching question and saves the updated bank (ADM-006).
     * The remaining questions must meet the bank minimums (ADM-007, DATA-003).
     *
     * @param question the question to remove, identified by its contents
     * @throws QuestionMinimumException if deletion would leave fewer than 30 questions in total
     *                                  or leave a difficulty with no questions
     * @throws IllegalArgumentException if the question is absent from the bank
     * @throws IOException              if the updated bank cannot be saved
     */
    @Override
    public void deleteQuestion(Question question) throws QuestionMinimumException, IllegalArgumentException, IOException {
        var questions = new ArrayList<>(bank.allQuestions());
        AdminBankValidator.checkDeleteQuestion(questions, question);
        questions.remove(question);
        saveQuestions(questions);
    }

    /**
     * Validates both entries and saves the new administrator password in the encrypted
     * bank alongside the current questions (ADM-008, SEC-002).
     *
     * @param newPassword             the first entry of the new password
     * @param newPasswordConfirmation the second entry of the new password
     * @throws InvalidPasswordChangeException if either entry is blank or contains a tab, line feed,
     *                                        or carriage return, or if the entries differ
     * @throws IOException                    if the updated bank cannot be saved
     */
    @Override
    public void changePassword(String newPassword, String newPasswordConfirmation) throws InvalidPasswordChangeException, IOException {
        AdminBankValidator.checkChangePassword(newPassword, newPasswordConfirmation);
        var questions = bank.allQuestions();
        bank.saveContents(new QuestionBankFormat.BankContents(newPassword, questions));
    }

    /**
     * Saves the updated questions and the current administrator password to the encrypted bank.
     *
     * @param questions the complete list of questions in the order to save them
     * @throws IOException if the updated bank cannot be saved
     */
    private void saveQuestions(List<Question> questions) throws IOException {
        var newContents = new QuestionBankFormat.BankContents(bank.adminPassword(), questions);
        bank.saveContents(newContents);
    }
}

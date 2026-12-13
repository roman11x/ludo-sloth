package Model.question.admin;

import Model.question.Question;
import Model.question.QuestionDifficulty;

import java.util.ArrayList;
import java.util.List;

/**
 * Validates proposed changes to the question bank and its administrator password before saving.
 * Edits and deletions are evaluated against a temporary list of the proposed questions.
 * <p>
 * SRS 3.2.9 (Question Bank Administration): ADM-007 with DATA-003 (keep at least 30 questions
 * and at least one per difficulty) and ADM-008 (password change). Rejecting duplicate questions
 * is a team decision, not an SRS requirement.
 */
public final class AdminBankValidator {
    private static final String TAB = "\t";
    private static final String LINE_BREAK = "\n";
    private static final String CARRIAGE_RETURN = "\r";
    /**
     * The minimum total number of questions the bank must retain (DATA-003).
     */
    private static final int MINIMUM_QUESTIONS = 30;

    /**
     * Prevents instantiation of this utility class.
     */
    private AdminBankValidator() {
    }

    /**
     * Checks a proposed addition for an existing matching question.
     * <p>
     * Team decision (not in the SRS): the bank holds no duplicate questions.
     *
     * @param questions the questions currently in the bank
     * @param question  the proposed addition
     * @throws DuplicateQuestionException if the bank already contains an equal question
     */
    static void checkAddedQuestion(List<Question> questions, Question question)
            throws DuplicateQuestionException {
        checkDuplicateQuestion(questions, question);
    }

    /**
     * Checks that the original question exists and validates the proposed replacement.
     * An unchanged replacement for an existing question passes validation.
     * <p>
     * SRS: ADM-007 (reject a difficulty edit that would break DATA-003). Rejecting a replacement
     * that duplicates another question is a team decision.
     *
     * @param questions   the questions currently in the bank
     * @param oldQuestion the existing question to replace
     * @param newQuestion the proposed replacement
     * @throws DuplicateQuestionException if the replacement matches another question in the bank
     * @throws QuestionMinimumException   if the edit would leave the original difficulty with no questions
     * @throws IllegalArgumentException   if the original question is absent from the bank
     */
    static void checkEditedQuestion(List<Question> questions, Question oldQuestion,
                                    Question newQuestion) throws
            DuplicateQuestionException, QuestionMinimumException {
        checkInBank(questions, oldQuestion);
        if (oldQuestion.equals(newQuestion)) {
            return;
        }
        checkDuplicateQuestion(questions, newQuestion);
        var editedList = new ArrayList<>(questions.stream()
                .filter(q -> !q.equals(oldQuestion))
                .toList());
        editedList.add(newQuestion);
        checkDifficultyMinimum(editedList, oldQuestion.difficulty());
    }

    /**
     * Checks that the question exists and that its deletion preserves the bank minimums (ADM-007).
     * The minimum for the question's difficulty is checked before the minimum total.
     * <p>
     * SRS: DATA-003 (at least 30 questions, and at least one per difficulty, at all times).
     *
     * @param questions the questions currently in the bank
     * @param question  the existing question to delete
     * @throws QuestionMinimumException if the deletion would leave the question's difficulty with
     *                                  no questions or the bank with fewer than 30 questions
     * @throws IllegalArgumentException if the question is absent from the bank
     */
    static void checkDeleteQuestion(List<Question> questions, Question question)
            throws QuestionMinimumException {
        checkInBank(questions, question);
        var editedList = questions.stream()
                .filter(q -> !q.equals(question))
                .toList();
        checkDifficultyMinimum(editedList, question.difficulty());
        if (editedList.size() < MINIMUM_QUESTIONS) {
            throw QuestionMinimumException.notEnoughQuestions();
        }
    }

    /**
     * Validates both entries of the proposed password (ADM-008).
     * Checks for blank entries, tabs ({@code \t}), line feeds ({@code \n}), and carriage
     * returns ({@code \r}) before comparing the entries.
     *
     * @param newPassword             the first entry of the new password
     * @param newPasswordConfirmation the second entry of the new password
     * @throws InvalidPasswordChangeException if either entry is {@linkplain String#isBlank() blank}
     *                                        or contains a tab, line feed, or carriage return, or if
     *                                        the entries differ
     */
    static void checkChangePassword(String newPassword, String newPasswordConfirmation)
            throws InvalidPasswordChangeException {
        if (newPassword.isBlank() || newPasswordConfirmation.isBlank()) {
            throw InvalidPasswordChangeException.emptyPassword();
        }
        if (newPassword.contains(LINE_BREAK) || newPasswordConfirmation.contains(LINE_BREAK)) {
            throw InvalidPasswordChangeException.invalidPasswordCharacters();
        }
        if (newPassword.contains(TAB) || newPasswordConfirmation.contains(TAB)) {
            throw InvalidPasswordChangeException.invalidPasswordCharacters();
        }
        if (newPassword.contains(CARRIAGE_RETURN) || newPasswordConfirmation.contains(CARRIAGE_RETURN)) {
            throw InvalidPasswordChangeException.invalidPasswordCharacters();
        }
        if (!newPassword.equals(newPasswordConfirmation)) {
            throw InvalidPasswordChangeException.passwordMismatch();
        }
    }

    /**
     * Checks whether any question in the supplied list equals the candidate.
     *
     * @param questions the questions to search
     * @param question  the candidate to compare
     * @throws DuplicateQuestionException if an equal question is present
     */
    private static void checkDuplicateQuestion(List<Question> questions, Question question)
            throws DuplicateQuestionException {

        for (Question q : questions) {
            if (q.equals(question)) {
                throw new DuplicateQuestionException();
            }
        }
    }

    /**
     * Checks that the proposed bank retains at least one question at the given difficulty.
     *
     * @param questions  the questions that would result from the proposed change
     * @param difficulty the difficulty to check
     * @throws QuestionMinimumException if the proposed list contains no questions at that difficulty
     */
    private static void checkDifficultyMinimum(List<Question> questions,
                                               QuestionDifficulty difficulty)
            throws QuestionMinimumException {
        var count = questions.stream()
                .filter(q -> q.difficulty() == difficulty)
                .count();

        if (count < 1) {
            throw QuestionMinimumException.notEnoughQuestionsAtEachDifficulty();
        }
    }

    /**
     * Requires the question targeted by an edit or deletion to be present in the bank.
     *
     * @param questions the questions currently in the bank
     * @param question  the existing question targeted by the operation
     * @throws IllegalArgumentException if the bank contains no equal question
     */
    private static void checkInBank(List<Question> questions, Question question) {
        if (!questions.contains(question)) {
            throw new IllegalArgumentException("The question is not in the bank");
        }
    }
}

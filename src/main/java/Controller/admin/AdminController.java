package Controller.admin;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;

import Model.question.Question;
import Model.question.QuestionDifficulty;
import Model.question.admin.DuplicateQuestionException;
import Model.question.admin.InvalidPasswordChangeException;
import Model.question.admin.QuestionBankAdmin;
import Model.question.admin.QuestionMinimumException;
import View.admin.AdminLoginView;
import View.admin.ChangePasswordView;
import View.admin.QuestionFormView;
import View.admin.QuestionListView;
import javafx.scene.Parent;

/**
 * Connects the administrator login and the question list to the session's
 * {@link QuestionBankAdmin} (US-17, US-18; ADM-001 to ADM-004).
 * <p>
 * One controller is one administration visit. It is created from the Main Menu only, so
 * administration is never reachable during a game (ADM-003). The question list is shown only
 * after the correct password; "Back to Main Menu" ends the session, so the next visit, with a
 * new controller, asks for the password again.
 * <p>
 * Hooks for adding, editing and deleting questions and changing the password: those actions
 * use {@link #selectedQuestion()} to find the question chosen in the list, apply the change
 * through the admin bank, then call {@link #reloadQuestionList()} (UI-038).
 */
public class AdminController {

    static final String EMPTY_PASSWORD_MESSAGE = "Please enter the administrator password.";
    static final String WRONG_PASSWORD_MESSAGE =
            "Incorrect password. Try again, or go back to the Main Menu.";
    static final String SAVE_FAILED_MESSAGE =
            "Could not save changes to the question bank. Please try again.";
    static final String PASSWORD_SAVE_FAILED_MESSAGE =
            "Could not save the new password. Please try again.";
    static final String DISTINCT_CHOICES_MESSAGE =
            "All four answer choices must be different.";

    /** What a login attempt led to. */
    enum LoginOutcome { ACCEPTED, EMPTY, WRONG }

    /**
     * The questions as the list shows them, in bank order, with the count per difficulty.
     *
     * @param texts          the question texts
     * @param difficulties   "Easy", "Medium" or "Hard" for each question
     * @param correctAnswers the correct answer of each question, with its number, e.g. "3. Model"
     */
    record QuestionRows(List<String> texts, List<String> difficulties, List<String> correctAnswers,
                        int easy, int medium, int hard) {
        int total() {
            return texts.size();
        }
    }

    private final Consumer<Parent> showScreen;
    private final Runnable onMainMenu;
    private final QuestionBankAdmin bank;
    private final AdminLoginView loginView = new AdminLoginView();
    private QuestionListView listView;
    private QuestionFormView formView;
    private ChangePasswordView passwordView;
    private List<Question> shownQuestions = List.of();
    private Question editingQuestion;
    private boolean loggedIn = false;

    /**
     * @param showScreen     puts a screen's root node into the application window
     * @param onMainMenu     shows the Main Menu; called after the session has ended
     * @param bankController the startup bank loading; its admin bank is the one administered
     */
    public AdminController(Consumer<Parent> showScreen, Runnable onMainMenu, BankController bankController) {
        this.showScreen = Objects.requireNonNull(showScreen, "showScreen");
        this.onMainMenu = Objects.requireNonNull(onMainMenu, "onMainMenu");
        this.bank = Objects.requireNonNull(
                Objects.requireNonNull(bankController, "bankController").getAdminBank(), "admin bank");
        loginView.setOnLogIn(this::logIn);
        loginView.setOnBack(this::backToMainMenu);
    }

    /**
     * Shows the administrator login screen (ADM-001).
     */
    public void showLogin() {
        showScreen.accept(loginView.getRoot());
        loginView.focusPassword();
    }

    /**
     * Reads the questions from the admin bank again and shows them in the list, keeping the
     * selected row where possible (UI-038). Does nothing unless the administrator is logged in.
     */
    public void reloadQuestionList() {
        if (!loggedIn || listView == null) {
            return;
        }
        shownQuestions = bank.allQuestions();
        QuestionRows rows = questionRows(shownQuestions);
        listView.showQuestions(rows.texts(), rows.difficulties(), rows.correctAnswers());
        listView.showCounts(rows.total(), rows.easy(), rows.medium(), rows.hard());
    }

    /**
     * Hook for Edit and Delete: the question selected in the list.
     *
     * @return the selected question as last loaded from the bank, or {@code null} if none is selected
     */
    Question selectedQuestion() {
        if (listView == null) {
            return null;
        }
        int index = listView.selectedQuestionIndex();
        return index >= 0 && index < shownQuestions.size() ? shownQuestions.get(index) : null;
    }

    private void logIn(String password) {
        String failure = loginFailureMessage(bank, password);
        if (failure != null) {
            loginView.showLoginFailed(failure);
            return;
        }
        loggedIn = true;
        loginView.clearPassword();
        showQuestionList();
    }

    private void showQuestionList() {
        if (!loggedIn) {
            return;
        }
        if (listView == null) {
            listView = new QuestionListView();
            listView.setOnAdd(this::openAddQuestion);
            listView.setOnEdit(this::openEditQuestion);
            listView.setOnDelete(this::deleteSelectedQuestion);
            listView.setOnChangePassword(this::openChangePassword);
            listView.setOnBack(this::backToMainMenu);
        }
        reloadQuestionList();
        showScreen.accept(listView.getRoot());
    }

    private void openAddQuestion() {
        if (!loggedIn || listView == null) {
            return;
        }
        listView.clearStatus();
        editingQuestion = null;
        ensureFormView();
        formView.showAdd();
        showScreen.accept(formView.getRoot());
    }

    private void openEditQuestion() {
        if (!loggedIn || listView == null) {
            return;
        }
        Question selected = selectedQuestion();
        if (selected == null) {
            return;
        }
        listView.clearStatus();
        editingQuestion = selected;
        ensureFormView();
        formView.showEdit(selected.text(), selected.answers(), selected.correctIndex(),
                difficultyName(selected.difficulty()));
        showScreen.accept(formView.getRoot());
    }

    private void ensureFormView() {
        if (formView == null) {
            formView = new QuestionFormView();
            formView.setOnSave(this::saveQuestionForm);
            formView.setOnCancel(this::returnToQuestionList);
        }
    }

    private void saveQuestionForm(String text, List<String> choices, int correctIndex, String difficulty) {
        if (!loggedIn || listView == null || formView == null) {
            return;
        }
        boolean editing = editingQuestion != null;
        String error = editing
                ? editQuestion(bank, editingQuestion, text, choices, correctIndex, difficulty)
                : addQuestion(bank, text, choices, correctIndex, difficulty);
        if (error != null) {
            formView.showError(error);
            return;
        }
        editingQuestion = null;
        reloadQuestionList();
        listView.showStatus(editing ? "Question updated." : "Question added.", false);
        showScreen.accept(listView.getRoot());
    }

    private void deleteSelectedQuestion() {
        if (!loggedIn || listView == null) {
            return;
        }
        Question selected = selectedQuestion();
        if (selected == null) {
            return;
        }
        if (!listView.confirmDelete(selected.text())) {
            return;
        }
        String error = deleteQuestion(bank, selected);
        if (error != null) {
            listView.showStatus(error, true);
            return;
        }
        reloadQuestionList();
        listView.showStatus("Question deleted.", false);
    }

    private void openChangePassword() {
        if (!loggedIn || listView == null) {
            return;
        }
        listView.clearStatus();
        if (passwordView == null) {
            passwordView = new ChangePasswordView();
            passwordView.setOnSave(this::savePasswordChange);
            passwordView.setOnCancel(this::cancelPasswordChange);
        }
        passwordView.reset();
        showScreen.accept(passwordView.getRoot());
        passwordView.focusNewPassword();
    }

    private void savePasswordChange(String newPassword, String confirmation) {
        if (!loggedIn || listView == null || passwordView == null) {
            return;
        }
        String error = changePassword(bank, newPassword, confirmation);
        if (error != null) {
            passwordView.showError(error);
            return;
        }
        passwordView.clearPasswords();
        reloadQuestionList();
        listView.showStatus("Administrator password changed.", false);
        showScreen.accept(listView.getRoot());
    }

    private void cancelPasswordChange() {
        if (passwordView != null) {
            passwordView.clearPasswords();
        }
        returnToQuestionList();
    }

    private void returnToQuestionList() {
        editingQuestion = null;
        if (!loggedIn || listView == null) {
            return;
        }
        showScreen.accept(listView.getRoot());
    }

    private void backToMainMenu() {
        loggedIn = false;
        editingQuestion = null;
        shownQuestions = List.of();
        loginView.clearPassword();
        if (passwordView != null) {
            passwordView.clearPasswords();
        }
        if (listView != null) {
            listView.clearStatus();
        }
        onMainMenu.run();
    }

    /**
     * Checks a login attempt without revealing anything about the password (ADM-002).
     *
     * @param bank     the admin bank holding the password
     * @param password the entered password; an empty entry is not checked against the bank
     * @return the outcome of the attempt
     */
    static LoginOutcome checkPassword(QuestionBankAdmin bank, String password) {
        if (password == null || password.isEmpty()) {
            return LoginOutcome.EMPTY;
        }
        return bank.validatePassword(password) ? LoginOutcome.ACCEPTED : LoginOutcome.WRONG;
    }

    /**
     * The message the login screen shows after an attempt (ADM-002). It is a fixed text, so it
     * never contains the entered or the real password.
     *
     * @param bank     the admin bank holding the password
     * @param password the entered password
     * @return the failure message, or {@code null} if the password is correct
     */
    static String loginFailureMessage(QuestionBankAdmin bank, String password) {
        return switch (checkPassword(bank, password)) {
            case ACCEPTED -> null;
            case EMPTY -> EMPTY_PASSWORD_MESSAGE;
            case WRONG -> WRONG_PASSWORD_MESSAGE;
        };
    }

    /**
     * Turns the bank's questions into the plain values the list shows (ADM-004).
     *
     * @param questions the questions in bank order
     * @return their texts, difficulty names and correct answers, and the count per difficulty
     */
    static QuestionRows questionRows(List<Question> questions) {
        List<String> texts = new ArrayList<>(questions.size());
        List<String> difficulties = new ArrayList<>(questions.size());
        List<String> correctAnswers = new ArrayList<>(questions.size());
        int[] counts = new int[QuestionDifficulty.values().length];
        for (Question question : questions) {
            texts.add(question.text());
            difficulties.add(difficultyName(question.difficulty()));
            correctAnswers.add((question.correctIndex() + 1) + ". "
                    + question.answers().get(question.correctIndex()));
            counts[question.difficulty().ordinal()]++;
        }
        return new QuestionRows(List.copyOf(texts), List.copyOf(difficulties), List.copyOf(correctAnswers),
                counts[QuestionDifficulty.EASY.ordinal()], counts[QuestionDifficulty.MEDIUM.ordinal()],
                counts[QuestionDifficulty.HARD.ordinal()]);
    }

    /**
     * Validates form inputs and adds the new question to {@code bank} (ADM-005, ADM-006).
     *
     * @return {@code null} on success, or a clear error message explaining why the add failed
     */
    static String addQuestion(QuestionBankAdmin bank, String text, List<String> choices,
                              int correctIndex, String difficultyName) {
        BuildResult built = buildQuestion(text, choices, correctIndex, difficultyName);
        if (built.error() != null) {
            return built.error();
        }
        try {
            bank.addQuestion(built.question());
            return null;
        } catch (DuplicateQuestionException e) {
            return e.getMessage();
        } catch (IOException e) {
            return SAVE_FAILED_MESSAGE;
        }
    }

    /**
     * Validates form inputs and replaces {@code original} in {@code bank} (ADM-005, ADM-006, ADM-007).
     *
     * @return {@code null} on success, or a clear error message explaining why the edit failed
     */
    static String editQuestion(QuestionBankAdmin bank, Question original, String text,
                               List<String> choices, int correctIndex, String difficultyName) {
        if (original == null) {
            return "Please select a question to edit.";
        }
        BuildResult built = buildQuestion(text, choices, correctIndex, difficultyName);
        if (built.error() != null) {
            return built.error();
        }
        try {
            bank.editQuestion(original, built.question());
            return null;
        } catch (DuplicateQuestionException | QuestionMinimumException | IllegalArgumentException e) {
            return e.getMessage();
        } catch (IOException e) {
            return SAVE_FAILED_MESSAGE;
        }
    }

    /**
     * Deletes {@code question} from {@code bank} (ADM-006, ADM-007).
     *
     * @return {@code null} on success, or a clear error message explaining why the deletion was rejected
     */
    static String deleteQuestion(QuestionBankAdmin bank, Question question) {
        if (question == null) {
            return "Please select a question to delete.";
        }
        try {
            bank.deleteQuestion(question);
            return null;
        } catch (QuestionMinimumException | IllegalArgumentException e) {
            return e.getMessage();
        } catch (IOException e) {
            return SAVE_FAILED_MESSAGE;
        }
    }

    /**
     * Changes the administrator password in {@code bank} without ever revealing either entry (ADM-008).
     *
     * @return {@code null} on success, or a fixed error message explaining why the change failed
     */
    static String changePassword(QuestionBankAdmin bank, String newPassword, String confirmation) {
        String first = newPassword == null ? "" : newPassword;
        String second = confirmation == null ? "" : confirmation;
        try {
            bank.changePassword(first, second);
            return null;
        } catch (InvalidPasswordChangeException e) {
            return e.getMessage();
        } catch (IOException e) {
            return PASSWORD_SAVE_FAILED_MESSAGE;
        }
    }

    private record BuildResult(Question question, String error) {
    }

    private static BuildResult buildQuestion(String text, List<String> choices,
                                             int correctIndex, String difficultyName) {
        if (text == null || text.isBlank()) {
            return new BuildResult(null, "Please enter the question text.");
        }
        if (choices == null || choices.size() != 4) {
            return new BuildResult(null, "Please enter all four answer choices.");
        }
        List<String> cleanedChoices = new ArrayList<>(4);
        for (int i = 0; i < 4; i++) {
            String choice = choices.get(i);
            if (choice == null || choice.isBlank()) {
                return new BuildResult(null, "Please enter answer choice " + (i + 1) + ".");
            }
            cleanedChoices.add(choice.strip());
        }
        if (correctIndex < 0 || correctIndex >= 4) {
            return new BuildResult(null, "Please select the correct answer.");
        }
        QuestionDifficulty difficulty = parseDifficulty(difficultyName);
        if (difficulty == null) {
            return new BuildResult(null, "Please select a difficulty (Easy, Medium or Hard).");
        }
        try {
            return new BuildResult(new Question(text.strip(), cleanedChoices, correctIndex, difficulty), null);
        } catch (IllegalArgumentException e) {
            if ("Answers must be distinct".equals(e.getMessage())) {
                return new BuildResult(null, DISTINCT_CHOICES_MESSAGE);
            }
            return new BuildResult(null, e.getMessage());
        }
    }

    private static QuestionDifficulty parseDifficulty(String difficultyName) {
        if (difficultyName == null || difficultyName.isBlank()) {
            return null;
        }
        return switch (difficultyName.strip().toUpperCase(Locale.ROOT)) {
            case "EASY" -> QuestionDifficulty.EASY;
            case "MEDIUM" -> QuestionDifficulty.MEDIUM;
            case "HARD" -> QuestionDifficulty.HARD;
            default -> null;
        };
    }

    private static String difficultyName(QuestionDifficulty difficulty) {
        String name = difficulty.name();
        return name.charAt(0) + name.substring(1).toLowerCase(Locale.ROOT);
    }
}

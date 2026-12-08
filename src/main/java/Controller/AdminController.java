package Controller;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;

import Model.question.Question;
import Model.question.QuestionDifficulty;
import Model.question.admin.QuestionBankAdmin;
import View.AdminLoginView;
import View.QuestionListView;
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
    private List<Question> shownQuestions = List.of();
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
            listView.setOnBack(this::backToMainMenu);
        }
        reloadQuestionList();
        showScreen.accept(listView.getRoot());
    }

    private void backToMainMenu() {
        loggedIn = false;
        shownQuestions = List.of();
        loginView.clearPassword();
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

    private static String difficultyName(QuestionDifficulty difficulty) {
        String name = difficulty.name();
        return name.charAt(0) + name.substring(1).toLowerCase(Locale.ROOT);
    }
}

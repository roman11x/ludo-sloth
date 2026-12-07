package Controller;

import java.util.Objects;
import java.util.function.Consumer;

import Model.question.QuestionBank;
import View.MainMenuView;
import javafx.scene.Parent;

/**
 * Handles main-menu navigation.
 */
public class MainMenuController {

    private final Consumer<Parent> showScreen;
    private final MainMenuView view = new MainMenuView();
    private final BankController bankController;
    private final QuestionBank bank;

    /**
     * @param showScreen puts a screen's root node into the application window
     * @param bankController the startup bank loading; its question bank is passed on to Game Setup
     *                       and its admin bank to Question Administration
     */
    public MainMenuController(Consumer<Parent> showScreen, BankController bankController) {
        this.showScreen = Objects.requireNonNull(showScreen, "showScreen");
        this.bankController = Objects.requireNonNull(bankController, "bankController");
        this.bank = bankController.getBank();
        view.setOnStartNewGame(this::openSetup);
        view.setOnGameHistory(this::openHistory);
        view.setOnQuestionAdministration(this::openAdministration);
    }

    /**
     * Shows the Main Menu in the window.
     */
    public void show() {
        showScreen.accept(view.getRoot());
    }

    /**
     * Opens Game Setup for a new game with the startup question bank.
     */
    public void openSetup() {
        new SetupController(showScreen, this::show, bank).show();
    }

    /**
     * Opens the administrator login for a new administration session (ADM-001, ADM-003).
     */
    public void openAdministration() {
        new AdminController(showScreen, this::show, bankController).showLogin();
    }

    /**
     * Development only (--dev-admin-list): opens the question list without the login.
     */
    public void openQuestionListWithoutLogin() {
        new AdminController(showScreen, this::show, bankController).showQuestionListWithoutLogin();
    }

    private void openHistory() {
        new HistoryController(showScreen, this::show).show();
    }
}

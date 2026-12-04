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
    private final QuestionBank bank;

    /**
     * @param showScreen puts a screen's root node into the application window
     * @param bankController the startup bank loading; its question bank is passed on to Game Setup
     */
    public MainMenuController(Consumer<Parent> showScreen, BankController bankController) {
        this.showScreen = Objects.requireNonNull(showScreen, "showScreen");
        this.bank = Objects.requireNonNull(bankController, "bankController").getBank();
        view.setOnStartNewGame(this::openSetup);
        view.setOnGameHistory(this::openHistory);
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

    private void openHistory() {
        new HistoryController(showScreen, this::show).show();
    }
}

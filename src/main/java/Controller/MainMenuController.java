package Controller;

import java.util.Objects;
import java.util.function.Consumer;

import Model.QuestionBank;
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
     * @param bank the question bank, loaded once at startup, passed on to Game Setup
     */
    public MainMenuController(Consumer<Parent> showScreen, QuestionBank bank) {
        this.showScreen = Objects.requireNonNull(showScreen, "showScreen");
        this.bank = bank;
        view.setOnStartNewGame(this::openSetup);
        view.setOnGameHistory(this::openHistory);
    }

    /**
     * Shows the Main Menu in the window.
     */
    public void show() {
        showScreen.accept(view.getRoot());
    }

    private void openSetup() {
        new SetupController(showScreen, this::show, bank).show();
    }

    private void openHistory() {
        new HistoryController(showScreen, this::show).show();
    }
}

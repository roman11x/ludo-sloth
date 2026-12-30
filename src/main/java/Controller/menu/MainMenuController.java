package Controller.menu;

import java.util.Objects;
import java.util.function.Consumer;

import Controller.admin.AdminController;
import Controller.admin.BankController;
import Controller.history.HistoryController;
import Controller.sound.SoundController;
import Controller.theme.AppearanceController;
import Controller.theme.ThemeController;
import Model.question.QuestionBank;
import View.menu.MainMenuView;
import javafx.scene.Parent;

/**
 * Handles main-menu navigation.
 */
public class MainMenuController {

    private final Consumer<Parent> showScreen;
    private final MainMenuView view = new MainMenuView();
    private final BankController bankController;
    private final QuestionBank bank;
    private final ThemeController theme;
    private final SoundController sounds;

    /**
     * @param showScreen puts a screen's root node into the application window
     * @param bankController the startup bank loading; its question bank is passed on to Game Setup
     *                       and its admin bank to Question Administration
     * @param theme the application's theme, changed on the Appearance screen
     * @param sounds the application's sound effects
     */
    public MainMenuController(Consumer<Parent> showScreen, BankController bankController, ThemeController theme,
                              SoundController sounds) {
        this.showScreen = Objects.requireNonNull(showScreen, "showScreen");
        this.bankController = Objects.requireNonNull(bankController, "bankController");
        this.bank = bankController.getBank();
        this.theme = Objects.requireNonNull(theme, "theme");
        this.sounds = Objects.requireNonNull(sounds, "sounds");
        view.setOnStartNewGame(this::openSetup);
        view.setOnGameHistory(this::openHistory);
        view.setOnQuestionAdministration(this::openAdministration);
        view.setOnAppearance(this::openAppearance);
        view.addSoundButton(sounds.newButton());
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
        new SetupController(showScreen, this::show, bank, sounds).show();
    }

    /**
     * Opens the administrator login for a new administration session (ADM-001, ADM-003).
     */
    public void openAdministration() {
        new AdminController(showScreen, this::show, bankController).showLogin();
    }

    /**
     * Opens the Appearance screen.
     */
    public void openAppearance() {
        new AppearanceController(showScreen, this::show, theme).show();
    }

    private void openHistory() {
        new HistoryController(showScreen, this::show).show();
    }
}

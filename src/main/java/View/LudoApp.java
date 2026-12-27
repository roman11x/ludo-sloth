package View;

import java.util.function.Consumer;

import Controller.admin.BankController;
import Controller.admin.BankFile;
import Controller.game.WindowCloseGuard;
import Controller.menu.MainMenuController;
import Controller.music.MusicService;
import Controller.music.MusicController;
import Controller.music.MusicSettingsController;
import Controller.music.MusicSettingsFile;
import Controller.music.MusicLibrary;
import View.music.MusicPlayerView;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.stage.Stage;

/**
 * The JavaFX application: creates the primary window and shows the first scene.
 */
public class LudoApp extends Application {

    // One application-scoped service; it opens no audio resources until a track is selected.
    private final MusicService musicService = new MusicService();
    private MusicController musicController;
    private MusicSettingsController musicSettings;

    public MusicService musicService() {
        return musicService;
    }

    /** Called only when JavaFX actually exits, not when a close confirmation is cancelled. */
    @Override
    public void stop() {
        try {
            if (musicController != null) musicController.close();
        } finally {
            try {
                if (musicSettings != null) musicSettings.close();
            } finally {
                musicService.close();
            }
        }
    }

    @Override
    public void start(Stage stage) {
        // Load the question bank through the Controller; the View only shows the outcome
        BankController bankController = new BankController(BankFile.bankPath());
        if (bankController.loadingFailed()) {
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setTitle("Error");
            alert.setHeaderText("Failed to load question bank");
            alert.setContentText("Check that the folder containing " + BankFile.bankPath() + " can be read" +
                    " and can be written to." );
            alert.showAndWait();
            Platform.exit();
            return;
        }
        // Set the window title
        stage.setTitle("Ludo – Team Sloth");
        MusicPlayerView musicView = new MusicPlayerView();
        musicSettings = new MusicSettingsController(musicService,
                new MusicSettingsFile(MusicSettingsFile.defaultPath()),
                new MusicLibrary(MusicLibrary.defaultDirectory()));
        musicController = new MusicController(musicService, musicView, musicSettings);
        ApplicationLayout layout = new ApplicationLayout(musicView.getRoot());
        // Preserve the previous 800x600 content area, with room for the compact music bar below.
        Scene scene = new Scene(layout, 800, 690);
        // Apply the shared look (white background, chunky square buttons)
        scene.getStylesheets().add(getClass().getResource("/View/ludo.css").toExternalForm());
        scene.getStylesheets().add(getClass().getResource("/View/music.css").toExternalForm());
        // Only the central screen changes; the same music view and player stay alive.
        Consumer<Parent> showScreen = layout::showScreen;
        // Show the first screen: a screen picked for development, or the Main Menu
        MainMenuController mainMenu = new MainMenuController(showScreen, bankController);
        if (!DeveloperPreviews.show(getParameters().getRaw(), showScreen, mainMenu)) {
            mainMenu.show();
        }
        // Attach the scene to the window
        stage.setScene(scene);
        installCloseGuard(stage, layout);
        // Never let the window shrink below the size the menu needs, so nothing is cut off
        stage.setMinWidth(500);
        stage.setMinHeight(570);
        // Show the window
        stage.show();
        if (bankController.wasRestored()) {
            // Show an alert message if the bank was tampered with
            // And notify the user that the factory bank was restored
            new Alert(Alert.AlertType.INFORMATION, "The question bank was tampered with," +
                    " as a result, the factory bank was restored").showAndWait();
        }
    }

    // Keep close dispatch tied to the active screen, including its unsaved-results guard.
    static void installCloseGuard(Stage stage, ApplicationLayout layout) {
        stage.setOnCloseRequest(event -> {
            if (!WindowCloseGuard.canClose(layout.currentScreen())) event.consume();
        });
    }

    /**
     * Starts JavaFX, which then calls {@code start}. The JAR starts through {@link Main} instead.
     *
     * @param args command-line arguments; a developer-preview screen name opens that screen
     */
    public static void main(String[] args) {
        // Launch the JavaFX runtime, which calls start()
        launch(args);
    }
}

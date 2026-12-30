package View;

import java.util.function.Consumer;

import Controller.admin.BankController;
import Controller.admin.BankFile;
import Controller.game.WindowCloseGuard;
import Controller.menu.MainMenuController;
import Controller.sound.SoundController;
import Controller.theme.AppearanceFile;
import Controller.theme.ThemeController;
import Controller.music.MusicPaths;
import Controller.music.MusicService;
import Controller.music.MusicController;
import Controller.music.MusicSettingsController;
import Model.music.MusicSettingsFile;
import Model.music.MusicLibrary;
import View.music.MusicPlayerView;
import View.material.MaterialDialog;
import View.material.Typography;
import View.sound.SoundMixer;
import View.theme.ThemeStylesheet;
import javafx.stage.Screen;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.collections.ListChangeListener;
import javafx.geometry.Rectangle2D;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.stage.Stage;
import javafx.stage.Window;

/**
 * The JavaFX application: creates the primary window and shows the first scene.
 */
public class LudoApp extends Application {
    private static final double START_WIDTH = 1024;
    private static final double START_HEIGHT = 700;
    private static final double MUSIC_BAR_HEIGHT = 136;

    // One application-scoped service; it opens no audio resources until a track is selected.
    private final MusicService musicService = new MusicService();
    private MusicController musicController;
    private MusicSettingsController musicSettings;
    private ThemeController theme;

    /** Returns the one application-owned player shared by all screens. */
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
                try {
                    musicService.close();
                } finally {
                    if (theme != null) theme.close();
                }
            }
        }
    }

    @Override
    public void start(Stage stage) {
        Typography.load();
        // Load the question bank through the Controller; the View only shows the outcome
        BankController bankController = new BankController(BankFile.bankPath());
        if (bankController.loadingFailed()) {
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setTitle("Error");
            alert.setHeaderText("Failed to load question bank");
            alert.setContentText("Check that the folder containing " + BankFile.bankPath() + " can be read" +
                    " and can be written to." );
            MaterialDialog.prepare(alert, null);
            alert.showAndWait();
            Platform.exit();
            return;
        }
        // Set the window title
        stage.setTitle("Ludo – Team Sloth");
        MusicPlayerView musicView = new MusicPlayerView();
        musicSettings = new MusicSettingsController(musicService,
                new MusicSettingsFile(MusicPaths.settingsFile()),
                new MusicLibrary(MusicPaths.libraryDirectory()));
        musicController = new MusicController(musicService, musicView, musicSettings);
        ApplicationLayout layout = new ApplicationLayout(musicView.getRoot());
        // Keep Material's initial content size, with room for the persistent music controls.
        Scene scene = new Scene(layout, START_WIDTH, START_HEIGHT + MUSIC_BAR_HEIGHT);
        // The same Material styles and theme apply to every screen and the music bar.
        theme = new ThemeController(AppearanceFile.path(), colours -> ThemeStylesheet.apply(scene, colours));
        theme.apply();
        theme.checkDesktop();
        onReturn(theme::checkDesktop);
        DeveloperPreviews.applyTheme(getParameters().getRaw(), theme);
        // Only the central screen changes; the same music view and player stay alive.
        Consumer<Parent> showScreen = layout::showScreen;
        // Show the first screen: a screen picked for development, or the Main Menu
        MainMenuController mainMenu = new MainMenuController(showScreen, bankController, theme,
                new SoundController(new SoundMixer(), SoundController.settingsPath()));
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
        fitToScreen(stage);
        if (bankController.wasRestored()) {
            // Show an alert message if the bank was tampered with
            // And notify the user that the factory bank was restored
            Alert alert = new Alert(Alert.AlertType.INFORMATION, "The question bank was tampered with," +
                    " as a result, the factory bank was restored");
            alert.setHeaderText("Question bank restored");
            MaterialDialog.prepare(alert, stage);
            alert.showAndWait();
        }
    }

    /**
     * Runs {@code action} whenever one of the application's windows gets the focus: the player may have
     * changed the wallpaper while another application was in use. While a question is open, it gets the
     * focus and not the main window.
     */
    private static void onReturn(Runnable action) {
        ChangeListener<Boolean> focus = (obs, was, focused) -> {
            if (focused) {
                action.run();
            }
        };
        Window.getWindows().addListener((ListChangeListener<Window>) change -> {
            while (change.next()) {
                change.getAddedSubList().forEach(window -> window.focusedProperty().addListener(focus));
                change.getRemoved().forEach(window -> window.focusedProperty().removeListener(focus));
            }
        });
    }

    /** Makes a window that is larger than its screen fit the space the taskbar and docks leave free. */
    private static void fitToScreen(Stage stage) {
        Rectangle2D free = Screen.getPrimary().getVisualBounds();
        if (stage.getWidth() > free.getWidth()) {
            stage.setWidth(free.getWidth());
            stage.setX(free.getMinX());
        }
        if (stage.getHeight() > free.getHeight()) {
            stage.setHeight(free.getHeight());
            stage.setY(free.getMinY());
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

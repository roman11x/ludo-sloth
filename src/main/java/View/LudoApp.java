package View;

import java.util.function.Consumer;

import Controller.admin.BankController;
import Controller.admin.BankFile;
import Controller.game.WindowCloseGuard;
import Controller.menu.MainMenuController;
import Controller.sound.SoundController;
import Controller.theme.AppearanceFile;
import Controller.theme.ThemeController;
import View.material.MaterialDialog;
import View.material.Typography;
import View.sound.SoundMixer;
import View.theme.ThemeStylesheet;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.collections.ListChangeListener;
import javafx.geometry.Rectangle2D;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.layout.Region;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.Window;

/**
 * The JavaFX application: creates the primary window and shows the first scene.
 */
public class LudoApp extends Application {

    private static final double START_WIDTH = 1024;
    private static final double START_HEIGHT = 700;

    private ThemeController theme;

    @Override
    public void start(Stage stage) {
        // The fonts first, so that every window has them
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
        // Create the scene; its root is replaced by whichever screen is shown
        Scene scene = new Scene(new Region(), START_WIDTH, START_HEIGHT);
        // Show it in the colours the player chose
        theme = new ThemeController(AppearanceFile.path(), colours -> ThemeStylesheet.apply(scene, colours));
        theme.apply();
        theme.checkDesktop();
        onReturn(theme::checkDesktop);
        DeveloperPreviews.applyTheme(getParameters().getRaw(), theme);
        // Screens switch by replacing the scene's root, so the window keeps its size and maximised state
        Consumer<Parent> showScreen = scene::setRoot;
        // Show the first screen: a screen picked for development, or the Main Menu
        MainMenuController mainMenu = new MainMenuController(showScreen, bankController, theme,
                new SoundController(new SoundMixer(), SoundController.settingsPath()));
        if (!DeveloperPreviews.show(getParameters().getRaw(), showScreen, mainMenu)) {
            mainMenu.show();
        }
        // Attach the scene to the window
        stage.setScene(scene);
        stage.setOnCloseRequest(event -> {
            if (!WindowCloseGuard.canClose(scene.getRoot())) event.consume();
        });
        // Never let the window shrink below the size the menu needs, so nothing is cut off
        stage.setMinWidth(500);
        stage.setMinHeight(480);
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

    /** Called by JavaFX when the application closes. */
    @Override
    public void stop() {
        // There is none if the application closed because the question bank could not be loaded
        if (theme != null) {
            theme.close();
        }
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

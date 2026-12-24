package View;

import java.util.function.Consumer;

import Controller.admin.BankController;
import Controller.admin.BankFile;
import Controller.game.WindowCloseGuard;
import Controller.menu.MainMenuController;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.layout.Region;
import javafx.stage.Stage;

/**
 * The JavaFX application: creates the primary window and shows the first scene.
 */
public class LudoApp extends Application {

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
        // Create an 800x600 scene; its root is replaced by whichever screen is shown
        Scene scene = new Scene(new Region(), 800, 600);
        // Apply the shared look (white background, chunky square buttons)
        scene.getStylesheets().add(getClass().getResource("/View/ludo.css").toExternalForm());
        // Screens switch by replacing the scene's root, so the window keeps its size and maximised state
        Consumer<Parent> showScreen = scene::setRoot;
        // Show the first screen: a screen picked for development, or the Main Menu
        MainMenuController mainMenu = new MainMenuController(showScreen, bankController);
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
        if (bankController.wasRestored()) {
            // Show an alert message if the bank was tampered with
            // And notify the user that the factory bank was restored
            new Alert(Alert.AlertType.INFORMATION, "The question bank was tampered with," +
                    " as a result, the factory bank was restored").showAndWait();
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

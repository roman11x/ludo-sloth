package View;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import Controller.admin.BankController;
import Controller.menu.MainMenuController;
import Controller.sound.SoundController;
import Controller.theme.ThemeController;
import View.sound.SoundPlayer;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Labeled;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Pane;
import javafx.stage.Stage;
import javafx.stage.Window;

/** The previews' windows and the board under them name the same player (opt in with {@code -Dsloth.fx.tests=true}). */
@EnabledIfSystemProperty(named = "sloth.fx.tests", matches = "true")
class DeveloperPreviewsUiTest {

    @TempDir
    private Path folder;
    private Stage stage;

    @BeforeEach
    void openWindow() throws Exception {
        // A palette, so that the test does not look at this computer's wallpaper
        Files.writeString(folder.resolve("appearance.properties"), "palette=montclair\n");
        try {
            CompletableFuture<Void> ready = new CompletableFuture<>();
            Platform.startup(() -> {
                Platform.setImplicitExit(false);
                ready.complete(null);
            });
            ready.get(15, TimeUnit.SECONDS);
        } catch (IllegalStateException alreadyRunning) {
            // JavaFX was started by an earlier test in the same JVM
        }
        fx(() -> {
            stage = new Stage();
            stage.setScene(new Scene(new Pane(), 1024, 700));
            stage.show();
            return null;
        });
    }

    @AfterEach
    void closeWindows() throws Exception {
        fx(() -> {
            List.copyOf(Window.getWindows()).forEach(Window::hide);
            return null;
        });
    }

    @Test
    void everyQuestionIsForThePlayerWhoseTurnIsShown() throws Exception {
        open("--dev-question");
        for (String player : List.of("Maya", "Daniel", "Noa")) {
            fx(() -> {
                assertEquals(player + "'s turn", text(stage.getScene().getRoot(), ".ludo-turn-line"));
                Scene dialog = dialog().getScene();
                assertTrue(text(dialog.getRoot(), ".question-player").startsWith(player));
                press(dialog, KeyCode.DIGIT1);
                dialog.getRoot().lookupAll(".button").stream()
                        .map(Button.class::cast)
                        .filter(button -> button.getText().startsWith("Continue")).findFirst().orElseThrow().fire();
                return null;
            });
        }
    }

    @Test
    void surprisesAreForThePlayerWhoseTurnIsShown() throws Exception {
        open("--dev-surprise");
        fx(() -> {
            assertEquals("Maya's turn", text(stage.getScene().getRoot(), ".ludo-turn-line"));
            assertTrue(text(dialog().getScene().getRoot(), ".surprise-player").startsWith("Maya"));
            return null;
        });
    }

    private void open(String preview) throws Exception {
        fx(() -> {
            Scene scene = stage.getScene();
            MainMenuController menu = new MainMenuController(scene::setRoot,
                    new BankController(folder.resolve("questions.enc")),
                    new ThemeController(folder.resolve("appearance.properties"), colours -> { }),
                    new SoundController(SoundPlayer.SILENT, folder.resolve("sounds.properties")));
            return DeveloperPreviews.show(List.of(preview), scene::setRoot, menu);
        });
        // The preview opens its window in a later step
        fx(() -> null);
    }

    private Window dialog() {
        return Window.getWindows().stream().filter(window -> window != stage).findFirst().orElseThrow();
    }

    private static String text(Parent root, String selector) {
        root.applyCss();
        return ((Labeled) root.lookup(selector)).getText();
    }

    private static void press(Scene scene, KeyCode key) {
        scene.getRoot().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", key, false, false, false, false));
    }

    private static <T> T fx(Supplier<T> action) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.complete(action.get());
            } catch (Throwable failure) {
                result.completeExceptionally(failure);
            }
        });
        return result.get(15, TimeUnit.SECONDS);
    }
}

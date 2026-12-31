package Controller.menu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import Controller.sound.SoundController;
import Model.question.StubQuestionBank;
import View.sound.SoundPlayer;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.TextField;
import javafx.scene.layout.Region;
import javafx.stage.Stage;

/** Starts a game from the setup form (opt in with {@code -Dsloth.fx.tests=true}). */
@EnabledIfSystemProperty(named = "sloth.fx.tests", matches = "true")
class GameStartUiTest {

    @TempDir
    private Path folder;
    private Stage stage;

    @BeforeAll
    static void startJavaFx() {
        Platform.startup(() -> Platform.setImplicitExit(false));
    }

    @BeforeEach
    void startGame() throws Exception {
        fx(() -> {
            stage = new Stage();
            stage.setScene(new Scene(new Region(), 1024, 700));
            stage.show();
            new SetupController(stage.getScene()::setRoot, () -> { }, new StubQuestionBank(),
                    new SoundController(SoundPlayer.SILENT, folder.resolve("sounds.properties"))).show();
            Node form = stage.getScene().getRoot();
            // Builds the form, which is otherwise done before the next frame
            form.applyCss();
            List<Node> names = List.copyOf(form.lookupAll(".text-field"));
            ((TextField) names.get(0)).setText("Maya");
            ((TextField) names.get(1)).setText("Omer");
            form.lookupAll(".button").stream().map(Button.class::cast)
                    .filter(button -> button.getText().equals("Start Game")).findFirst().orElseThrow().fire();
        });
    }

    @AfterEach
    void close() throws Exception {
        fx(stage::close);
    }

    @Test
    void theKeyboardFocusStartsOnRoll() throws Exception {
        fx(() -> assertEquals("Roll (Space)", focusedButton().getText()));
    }

    @Test
    void theNextRollClosesTheFactOfMasterSloth() throws Exception {
        fx(() -> {
            Node screen = stage.getScene().getRoot();
            Node bubble = screen.lookup(".sloth-bubble");
            ((Button) screen.lookup(".sloth")).fire();
            assertTrue(bubble.isVisible());
            focusedButton().fire();
            assertFalse(bubble.isVisible());
        });
    }

    private Button focusedButton() {
        return (Button) stage.getScene().getFocusOwner();
    }

    private static void fx(Runnable action) throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                action.run();
                done.complete(null);
            } catch (Throwable failure) {
                done.completeExceptionally(failure);
            }
        });
        done.get(15, TimeUnit.SECONDS);
    }
}

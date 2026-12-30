package Controller.menu;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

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
import javafx.scene.control.Labeled;
import javafx.scene.control.TextField;
import javafx.scene.layout.Region;
import javafx.stage.Stage;

/** Starts a game from the setup form (opt in with {@code -Dsloth.fx.tests=true}). */
@EnabledIfSystemProperty(named = "sloth.fx.tests", matches = "true")
class GameStartUiTest {

    @Test
    void theKeyboardFocusStartsOnRoll(@TempDir Path folder) throws Exception {
        CompletableFuture<Node> focused = new CompletableFuture<>();
        Platform.startup(() -> {
            try {
                Stage stage = new Stage();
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
                // After the first frame, when a screen without a focus gives it to its first control
                Platform.runLater(() -> {
                    focused.complete(stage.getScene().getFocusOwner());
                    stage.close();
                });
            } catch (Throwable failure) {
                focused.completeExceptionally(failure);
            }
        });
        assertEquals("Roll (Space)", ((Labeled) focused.get(15, TimeUnit.SECONDS)).getText());
    }
}

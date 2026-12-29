package Controller.sound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import View.sound.SoundButton;
import View.sound.SoundEffect;
import View.sound.SoundGroup;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.MenuItem;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.stage.Stage;

/** Uses the loudspeaker button in a window (opt in with {@code -Dsloth.fx.tests=true}). */
@EnabledIfSystemProperty(named = "sloth.fx.tests", matches = "true")
class SoundButtonUiTest {

    @TempDir
    private Path folder;
    private final List<SoundEffect> played = new ArrayList<>();
    private Stage stage;

    @Test
    void theLoudspeakerAndItsWindowDecideWhatIsHeard() throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.startup(() -> {
            try {
                use();
                done.complete(null);
            } catch (Throwable failure) {
                done.completeExceptionally(failure);
            } finally {
                stage.close();
            }
        });
        done.get(20, TimeUnit.SECONDS);
    }

    private void use() {
        SoundController sounds = controller();
        SoundButton menuButton = sounds.newButton();
        SoundButton gameButton = sounds.newButton();
        stage = new Stage();
        stage.setScene(new Scene(new HBox(menuButton, gameButton), 500, 300));
        stage.getScene().getStylesheets().add(getClass().getResource("/View/ludo.css").toExternalForm());
        stage.show();

        gameButton.show();
        click(gameButton.getItems().get(SoundGroup.DICE.ordinal()));
        assertTrue(gameButton.isShowing(), "the window stays open for another choice");
        assertEquals(List.of(SoundEffect.WIN), heard(sounds));

        menuButton.fire();
        assertEquals(List.of(), heard(sounds));
        assertEquals("Unmute sound effects", gameButton.getAccessibleText());
        assertTrue(gameButton.getItems().stream().allMatch(MenuItem::isDisable));
        assertEquals(List.of(), heard(controller()), "the choice is remembered");

        gameButton.fire();
        assertEquals(List.of(SoundEffect.WIN), heard(sounds), "the dice stay muted");
        assertFalse(menuButton.getItems().getFirst().isDisable());
        assertEquals(List.of(SoundEffect.WIN), heard(controller()));
    }

    private SoundController controller() {
        return new SoundController((effect, semitones, gain) -> played.add(effect), folder.resolve("sounds.properties"));
    }

    private List<SoundEffect> heard(SoundController sounds) {
        played.clear();
        sounds.play(SoundEffect.SIX);
        sounds.play(SoundEffect.WIN);
        return List.copyOf(played);
    }

    /** Clicks a row of the open window as a mouse does. */
    private static void click(MenuItem item) {
        Node row = ((CustomMenuItem) item).getContent();
        for (var type : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED, MouseEvent.MOUSE_CLICKED)) {
            row.fireEvent(new MouseEvent(type, 5, 5, 5, 5, MouseButton.PRIMARY, 1, false, false, false, false,
                    true, false, false, true, false, true, null));
        }
    }
}

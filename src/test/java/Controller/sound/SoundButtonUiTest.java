package Controller.sound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import View.game.BoardView;
import View.sound.SoundButton;
import View.sound.SoundEffect;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.MenuItem;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;

/** Uses the loudspeaker button on the game screen (opt in with {@code -Dsloth.fx.tests=true}). */
@EnabledIfSystemProperty(named = "sloth.fx.tests", matches = "true")
@Timeout(30)
class SoundButtonUiTest {

    @TempDir
    private Path folder;
    private final List<SoundEffect> played = new ArrayList<>();
    private int rolls;
    private Stage stage;
    private SoundController sounds;
    private SoundButton button;

    @BeforeAll
    static void startJavaFx() throws Exception {
        CompletableFuture<Void> ready = new CompletableFuture<>();
        Platform.startup(() -> ready.complete(null));
        ready.get(15, TimeUnit.SECONDS);
        Platform.setImplicitExit(false);
    }

    @BeforeEach
    void showGame() throws Exception {
        fx(() -> {
            sounds = controller();
            button = sounds.newButton();
            BoardView board = new BoardView();
            board.addSoundButton(button);
            board.getDiceView().setOnRoll(() -> rolls++);
            board.getDiceView().setRollEnabled(true);
            stage = new Stage();
            stage.setScene(new Scene(board.getRoot(), 900, 650));
            stage.getScene().getStylesheets().add(getClass().getResource("/View/ludo.css").toExternalForm());
            stage.show();
        });
    }

    @AfterEach
    void closeGame() throws Exception {
        fx(stage::close);
    }

    @ParameterizedTest
    @EnumSource(value = KeyCode.class, names = {"ENTER", "SPACE"})
    void theArrowsAndAKeyChooseAKindOfSound(KeyCode choose) throws Exception {
        fx(() -> {
            button.requestFocus();
            button.show();
        });
        waitUntilTheFirstKindIsMarked();
        fx(() -> press(KeyCode.DOWN));
        fx(() -> press(choose));
        fx(() -> {
            assertEquals(List.of(SoundEffect.SIX, SoundEffect.WIN), heard(sounds), "only the steps are muted");
            assertEquals(0, rolls, "a key for the window must not roll the dice");
        });
    }

    @Test
    void everyButtonShowsAndChangesTheSameChoices() throws Exception {
        fx(() -> {
            SoundButton menuButton = sounds.newButton();
            ((CheckMenuItem) button.getItems().getFirst()).setSelected(false);
            assertEquals(List.of(SoundEffect.STEP_RED, SoundEffect.WIN), heard(sounds));
            menuButton.fire();
            assertEquals(List.of(), heard(sounds));
            assertEquals("Unmute sound effects", button.getAccessibleText());
            assertTrue(button.getItems().stream().allMatch(MenuItem::isDisable));
            assertEquals(List.of(), heard(controller()), "the choice is remembered");

            button.fire();
            assertEquals(List.of(SoundEffect.STEP_RED, SoundEffect.WIN), heard(sounds), "the dice stay muted");
            assertFalse(menuButton.getItems().getFirst().isDisable());
            assertEquals(List.of(SoundEffect.STEP_RED, SoundEffect.WIN), heard(controller()));
        });
    }

    /** The window marks its first kind, the dice, a moment after it opens. */
    private void waitUntilTheFirstKindIsMarked() throws Exception {
        CompletableFuture<Void> marked = new CompletableFuture<>();
        while (!marked.isDone()) {
            fx(() -> {
                if (button.getItems().getFirst().getStyleableNode().isFocused()) {
                    marked.complete(null);
                }
            });
        }
    }

    private SoundController controller() {
        return new SoundController((effect, semitones, gain) -> played.add(effect), folder.resolve("sounds.properties"));
    }

    private List<SoundEffect> heard(SoundController controller) {
        played.clear();
        controller.play(SoundEffect.SIX);
        controller.play(SoundEffect.STEP_RED);
        controller.play(SoundEffect.WIN);
        return List.copyOf(played);
    }

    /** Presses a key as the keyboard does: it goes to the game's window, which passes it to an open menu first. */
    private void press(KeyCode key) {
        for (var type : List.of(KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED)) {
            Event.fireEvent(stage.getScene().getFocusOwner(), new KeyEvent(type, "", "", key, false, false, false, false));
        }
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
        done.get(10, TimeUnit.SECONDS);
    }
}

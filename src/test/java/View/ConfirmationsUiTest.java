package View;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

import View.admin.QuestionListView;
import View.game.BoardView;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.DialogPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * The two confirmations that lose something, answered from the keyboard (opt in with
 * {@code -Dsloth.fx.tests=true}): neither Enter nor Escape may go ahead on its own.
 */
@EnabledIfSystemProperty(named = "sloth.fx.tests", matches = "true")
class ConfirmationsUiTest {

    @BeforeAll
    static void startJavaFx() throws Exception {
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
    }

    @ParameterizedTest
    @EnumSource(value = KeyCode.class, names = {"ENTER", "ESCAPE"})
    void leavingTheGameNeedsMoreThanAKeyPress(KeyCode key) throws Exception {
        BoardView view = fx(BoardView::new);
        assertFalse(answer(view.getRoot(), () -> view.confirmLeaveGame(), dialog -> press(dialog, key)));
    }

    @ParameterizedTest
    @EnumSource(value = KeyCode.class, names = {"ENTER", "ESCAPE"})
    void deletingAQuestionNeedsMoreThanAKeyPress(KeyCode key) throws Exception {
        QuestionListView view = fx(QuestionListView::new);
        assertFalse(answer(view.getRoot(), () -> view.confirmDelete("What is 7 times 8?"),
                dialog -> press(dialog, key)));
    }

    @Test
    void theirOwnButtonsDoGoAhead() throws Exception {
        BoardView board = fx(BoardView::new);
        assertTrue(answer(board.getRoot(), () -> board.confirmLeaveGame(), dialog -> click(dialog, "Leave game")));
        QuestionListView list = fx(QuestionListView::new);
        assertTrue(answer(list.getRoot(), () -> list.confirmDelete("What is 7 times 8?"),
                dialog -> click(dialog, "Delete")));
    }

    /** Opens a confirmation over {@code screen}, acts on it once it shows, and returns its answer. */
    private static boolean answer(Parent screen, BooleanSupplier confirm,
                                  Consumer<DialogPane> action) throws Exception {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        boolean answer = fx(() -> {
            Stage stage = new Stage();
            Scene scene = new Scene(screen, 1024, 700);
            scene.getStylesheets().add(ConfirmationsUiTest.class.getResource("/View/ludo.css").toExternalForm());
            stage.setScene(scene);
            stage.show();
            PauseTransition shown = new PauseTransition(Duration.millis(200));
            shown.setOnFinished(event -> {
                Window dialog = Window.getWindows().stream()
                        .filter(window -> window.getScene().getRoot() instanceof DialogPane).findFirst().orElseThrow();
                try {
                    action.accept((DialogPane) dialog.getScene().getRoot());
                    assertFalse(dialog.isShowing(), "the key should have answered it");
                } catch (Throwable problem) {
                    failure.set(problem);
                    dialog.hide();
                }
            });
            shown.play();
            boolean result = confirm.getAsBoolean();
            stage.close();
            return result;
        });
        if (failure.get() != null) {
            throw new AssertionError(failure.get());
        }
        return answer;
    }

    private static void press(DialogPane dialog, KeyCode key) {
        Scene scene = dialog.getScene();
        for (var type : List.of(KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED)) {
            // Some keys answer when pressed, others when released
            if (scene.getWindow() != null && scene.getWindow().isShowing()) {
                Event.fireEvent(scene.getFocusOwner(), new KeyEvent(type, "", "", key, false, false, false, false));
            }
        }
    }

    private static void click(DialogPane dialog, String text) {
        Button button = (Button) dialog.getButtonTypes().stream()
                .filter(type -> type.getText().equals(text)).map(dialog::lookupButton).findFirst().orElseThrow();
        assertEquals(text, button.getText());
        button.fire();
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

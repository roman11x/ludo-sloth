package Controller.game;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import Model.game.Game;
import Model.game.GameBuilder;
import Model.player.Player;
import Model.player.PlayerColor;
import View.game.BoardView;
import View.sound.SoundEffect;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;

/** Plays the start of a real game and listens (opt in with {@code -Dsloth.fx.tests=true}). */
@Timeout(60)
@EnabledIfSystemProperty(named = "sloth.fx.tests", matches = "true")
class GameSoundsUiTest {

    private final BlockingQueue<SoundEffect> heard = new LinkedBlockingQueue<>();
    private Stage stage;
    private GameController controller;

    @Test
    void eachSoundIsHeardWhenThePlayerSeesWhatItIsAbout() throws Exception {
        Queue<Integer> rolls = new ArrayDeque<>(List.of(6, 3, 1));
        Game game = new GameBuilder(List.of(new Player("Maya", PlayerColor.RED), new Player("Omer", PlayerColor.GREEN)))
                .standardDie(rolls::remove).firstPlayerStarts().build();
        Platform.startup(() -> { });
        fx(() -> {
            BoardView view = new BoardView();
            controller = new GameController(view, game, (effect, semitones, gain) -> heard.add(effect));
            stage = new Stage();
            stage.setScene(new Scene(view.getRoot(), 900, 650));
            stage.show();
        });
        try {
            roll();
            expect(SoundEffect.DICE_ROLL, SoundEffect.SIX);
            fx(() -> stage.getScene().getRoot().lookup(".board-piece-selectable").fireEvent(
                    new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false)));
            expect(SoundEffect.LEAVE_CASTLE);
            roll();
            expect(SoundEffect.DICE_ROLL, SoundEffect.STEP_GREEN, SoundEffect.STEP_GREEN, SoundEffect.STEP_GREEN);
            roll();
            expect(SoundEffect.DICE_ROLL, SoundEffect.NO_MOVE);
        } finally {
            fx(() -> {
                controller.stop();
                stage.close();
            });
        }
    }

    /** Presses Roll as soon as the last move is over. */
    private void roll() throws Exception {
        CompletableFuture<Void> pressed = new CompletableFuture<>();
        while (!pressed.isDone()) {
            fx(() -> stage.getScene().getRoot().lookupAll(".ludo-button-primary").stream()
                    .filter(node -> !node.isDisabled()).findFirst().ifPresent(node -> {
                        ((Button) node).fire();
                        pressed.complete(null);
                    }));
            Thread.sleep(50);
        }
    }

    private void expect(SoundEffect... effects) throws InterruptedException {
        for (SoundEffect effect : effects) {
            assertEquals(effect, heard.poll(5, TimeUnit.SECONDS));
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

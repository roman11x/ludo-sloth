package Model.game;

import Model.board.SquareType;
import Model.player.PlayerColor;

import Controller.GameController;
import View.BoardView;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/** Native JavaFX check; opt in on a machine with a display using -Dsloth.fx.tests=true. */
@EnabledIfSystemProperty(named = "sloth.fx.tests", matches = "true")
class SurpriseUiSmokeTest {
    private static final AtomicReference<Throwable> asyncFailure = new AtomicReference<>();
    private record Running(SquareEffectIntegrationTest.Fixture f, BoardView board, Stage stage, GameController controller) { }

    @BeforeAll static void startFx() throws Exception {
        CompletableFuture<Void> ready = new CompletableFuture<>();
        Platform.startup(() -> {
            Platform.setImplicitExit(false);
            Thread.currentThread().setUncaughtExceptionHandler((t, e) -> asyncFailure.set(e));
            ready.complete(null);
        });
        ready.get(15, TimeUnit.SECONDS);
    }
    @AfterAll static void stopFx() { Platform.exit(); }

    private static <T> T fx(Supplier<T> action) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try { result.complete(action.get()); }
            catch (Throwable failure) { result.completeExceptionally(failure); }
        });
        return result.get(10, TimeUnit.SECONDS);
    }
    private static void waitFor(BooleanSupplier condition) throws Exception {
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
        while (System.nanoTime() < until) {
            if (asyncFailure.get() != null) throw new AssertionError("JavaFX callback failed", asyncFailure.get());
            if (fx(condition::getAsBoolean)) return;
            Thread.sleep(30);
        }
        fail("Timed out waiting for the UI");
    }
    private static Stage dialog(Running run) {
        return Window.getWindows().stream().filter(w -> w instanceof Stage s && s.getOwner() == run.stage() && s.isShowing())
                .map(w -> (Stage) w).findFirst().orElse(null);
    }
    private static Button button(Parent root, Predicate<String> text) {
        return root.lookupAll(".button").stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(b -> text.test(b.getText()) && b.isVisible()).findFirst().orElseThrow();
    }
    private static void clickContinue(Running run) throws Exception {
        fx(() -> { button(dialog(run).getScene().getRoot(), "Continue"::equals).fire(); return null; });
    }
    private static Running launch(int count, Map<Integer, SquareType> specials, int[] faces, int... events) throws Exception {
        return fx(() -> {
            var f = new SquareEffectIntegrationTest.Fixture(count, specials, faces, events);
            f.controller.stop(); // Use the real dialogs/board controller instead of the test Screen.
            f.move(SquareEffectIntegrationTest.GREEN, f.at(5));
            BoardView board = new BoardView();
            Stage stage = new Stage();
            Scene scene = new Scene(board.getRoot(), 1080, 850);
            scene.getStylesheets().add(SurpriseUiSmokeTest.class.getResource("/View/ludo.css").toExternalForm());
            stage.setScene(scene);
            stage.show();
            GameController controller = new GameController(board, f.game);
            button(board.getDiceView().getRoot(), text -> text.startsWith("Roll")).fire();
            return new Running(f, board, stage, controller);
        });
    }
    private static void close(Running run) throws Exception {
        fx(() -> { run.controller().stop(); run.stage().close(); return null; });
    }

    @Test
    void realBoardAndDialogsHandleAllSixEventsAndLockRollUntilContinue() throws Exception {
        for (int event : new int[]{0, 10, 20, 30, 60, 90}) {
            Running run = launch(2, Map.of(6, SquareType.SURPRISE), new int[]{1, 5}, event);
            try {
                // Opponent is initially in Castle: this case exercises the cancellation notice.
                waitFor(() -> dialog(run) != null);
                assertTrue(fx(() -> button(run.board().getDiceView().getRoot(), t -> t.startsWith("Roll")).isDisabled()));
                if (event == 10) {
                    fx(() -> { button(dialog(run).getScene().getRoot(), t -> t.contains("RED")).fire(); return null; });
                    waitFor(() -> run.f().game.opponentCancellationRoll().isPresent());
                }
                assertEquals(TurnPhase.WAITING_FOR_EFFECT, fx(() -> run.f().game.turnManager().phase()));
                clickContinue(run);
                waitFor(() -> run.f().game.pendingSquareEffect().isEmpty() && dialog(run) == null);
                assertFalse(fx(() -> button(run.board().getDiceView().getRoot(), t -> t.startsWith("Roll")).isDisabled()));
                assertEquals(1, run.f().draws.get());
                if (event == 90) {
                    assertTrue(fx(() -> run.f().game.turnManager().isUltraBoostTurn()));
                    assertTrue(fx(() -> run.board().getDiceView().getRoot().lookupAll(".label").stream()
                            .filter(javafx.scene.control.Label.class::isInstance).map(javafx.scene.control.Label.class::cast)
                            .anyMatch(label -> label.isVisible() && label.getText().contains("UltraBoost"))));
                }
            } finally { close(run); }
        }
    }

    @Test
    void realOpponentScreensChooseBeforeRollingAndRetargetWithoutAnotherRoll() throws Exception {
        Running run = launch(3, Map.of(6, SquareType.SURPRISE), new int[]{1, 5}, 10);
        try {
            // Put Red on the route before the initial roll animation completes.
            fx(() -> {
                run.f().move(SquareEffectIntegrationTest.RED, run.f().game.routes().get(PlayerColor.RED).positions().get(7));
                return null;
            });
            waitFor(() -> dialog(run) != null);
            assertEquals(1, run.f().standardCalls.get());
            fx(() -> { button(dialog(run).getScene().getRoot(), t -> t.contains("YELLOW")).fire(); return null; });
            waitFor(() -> run.f().game.pendingOpponentMove().orElseThrow().roll() == 5);
            assertEquals(2, run.f().standardCalls.get());
            fx(() -> { button(dialog(run).getScene().getRoot(), t -> t.contains("RED")).fire(); return null; });
            waitFor(() -> run.f().game.pendingOpponentMove().orElseThrow().selectedOpponent().color() == PlayerColor.RED);
            fx(() -> { button(dialog(run).getScene().getRoot(), t -> t.contains("moves back")).fire(); return null; });
            assertEquals(TurnPhase.WAITING_FOR_EFFECT, fx(() -> run.f().game.turnManager().phase()));
            clickContinue(run);
            waitFor(() -> run.f().game.pendingSquareEffect().isEmpty());
            assertEquals(2, run.f().standardCalls.get());
            assertEquals(1, run.f().boostCalls.get());
        } finally { close(run); }
    }

    @Test
    void realQuestionFeedbackWaitsThenContinuesIntoTheNextSurprise() throws Exception {
        Running run = launch(2, Map.of(6, SquareType.SURPRISE, 3, SquareType.QUESTION, 4, SquareType.SURPRISE),
                new int[]{1}, 30, 20);
        try {
            waitFor(() -> dialog(run) != null);
            clickContinue(run);
            waitFor(() -> dialog(run) != null && dialog(run).getTitle().contains("question"));
            fx(() -> {
                Node root = dialog(run).getScene().getRoot();
                root.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "1", "1", KeyCode.DIGIT1, false, false, false, false));
                return null;
            });
            assertEquals(run.f().at(3), fx(() -> run.f().location(SquareEffectIntegrationTest.GREEN)));
            clickContinue(run);
            waitFor(() -> dialog(run) != null && dialog(run).getTitle().contains("Surprise"));
            assertEquals(run.f().at(4), fx(() -> run.f().location(SquareEffectIntegrationTest.GREEN)));
            clickContinue(run);
            waitFor(() -> run.f().game.pendingSquareEffect().isEmpty());
            assertEquals(2, run.f().draws.get());
        } finally { close(run); }
    }

    @Test
    void hardSetupAndOrdinaryUltraDiceAreDistinctFromTemporarySurpriseMode() throws Exception {
        Game game = HardGameIntegrationTest.controlledBoard(Map.of(), new int[]{2}, new int[]{6},
                new java.util.concurrent.atomic.AtomicLong());
        HardGameIntegrationTest.move(game, HardGameIntegrationTest.GREEN, HardGameIntegrationTest.at(game, 0));
        record HardWindow(BoardView board, Stage stage, GameController controller) { }
        HardWindow run = fx(() -> {
            View.SetupView setup = new View.SetupView();
            Scene setupScene = new Scene(setup.getRoot(), 1080, 850);
            setupScene.getRoot().applyCss();
            setupScene.getRoot().layout();
            setup.getRoot().lookupAll(".radio-button").stream()
                    .filter(javafx.scene.control.RadioButton.class::isInstance)
                    .map(javafx.scene.control.RadioButton.class::cast)
                    .filter(b -> "Hard".equals(b.getText())).findFirst().orElseThrow().fire();
            assertEquals("Hard", setup.getDifficulty());
            BoardView board = new BoardView();
            Stage stage = new Stage();
            Scene scene = new Scene(board.getRoot(), 1080, 850);
            scene.getStylesheets().add(getClass().getResource("/View/ludo.css").toExternalForm());
            stage.setScene(scene); stage.show();
            GameController controller = new GameController(board, game);
            return new HardWindow(board, stage, controller);
        });
        try {
            fx(() -> {
                Parent root = run.board().getDiceView().getRoot();
                assertTrue(root.lookupAll(".label").stream().filter(javafx.scene.control.Label.class::isInstance)
                        .map(javafx.scene.control.Label.class::cast)
                        .anyMatch(l -> l.isVisible() && l.getText().equals("UltraBoost 1–6")));
                assertFalse(root.lookupAll(".label").stream().filter(javafx.scene.control.Label.class::isInstance)
                        .map(javafx.scene.control.Label.class::cast)
                        .anyMatch(l -> l.isVisible() && l.getText().startsWith("SURPRISE TURN")));
                button(root, text -> text.startsWith("Roll")).fire();
                return null;
            });
            waitFor(() -> game.turnManager().currentPlayer().color() == Model.player.PlayerColor.RED);
            fx(() -> {
                assertEquals(HardGameIntegrationTest.at(game, 10),
                        HardGameIntegrationTest.location(game, HardGameIntegrationTest.GREEN));
                var dice = run.board().getDiceView();
                dice.setUltraBoostTurn();
                assertTrue(dice.getRoot().lookupAll(".label").stream()
                        .filter(javafx.scene.control.Label.class::isInstance)
                        .map(javafx.scene.control.Label.class::cast)
                        .anyMatch(l -> l.isVisible() && l.getText().startsWith("SURPRISE TURN")));
                dice.setHardMode();
                assertFalse(dice.getRoot().lookupAll(".label").stream()
                        .filter(javafx.scene.control.Label.class::isInstance)
                        .map(javafx.scene.control.Label.class::cast)
                        .anyMatch(l -> l.isVisible() && l.getText().startsWith("SURPRISE TURN")));
                return null;
            });
        } finally {
            fx(() -> { run.controller().stop(); run.stage().close(); return null; });
        }
    }
}

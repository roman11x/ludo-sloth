package Model.game;

import Model.board.SquareType;
import Model.player.PlayerColor;

import Controller.GameController;
import Controller.ResultsController;
import Controller.WindowCloseGuard;
import View.BoardView;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.DialogPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
import javafx.util.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/** Native JavaFX check; opt in on a machine with a display using -Dsloth.fx.tests=true. */
@EnabledIfSystemProperty(named = "sloth.fx.tests", matches = "true")
class SurpriseUiSmokeTest {
    private static final AtomicReference<Throwable> asyncFailure = new AtomicReference<>();
    @TempDir Path resultsFolder;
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

    private record PendingResultsRun(Game game, BoardView board, Stage stage, GameController controller,
                                     ResultsController results, Path history, AtomicInteger presentations,
                                     AtomicLong completedAt, AtomicLong presentedAt) { }

    /** A real controller finishes its final move via the die animation, not by bypassing the UI. */
    private PendingResultsRun finishingGame(Path history) throws Exception {
        return fx(() -> {
            Game game = new Game(List.of(
                    new Model.player.Player("Green", PlayerColor.GREEN),
                    new Model.player.Player("Blue", PlayerColor.BLUE)), () -> 1,
                    new java.util.Random(42), new java.util.Random() {
                        @Override public int nextInt(int bound) { return 0; }
                    });
            var green = game.players().getFirst();
            var route = game.routes().get(PlayerColor.GREEN);
            for (int i = 0; i < 4; i++) {
                var piece = green.pieces().get(i);
                var source = game.board().occupancy().entrySet().stream()
                        .filter(e -> e.getValue().contains(piece)).findFirst().orElseThrow().getKey();
                game.board().movePiece(piece, source,
                        i < 3 ? route.finish() : route.positions().get(route.size() - 2));
            }
            AtomicLong completedAt = new AtomicLong();
            game.addListener(new GameListener() {
                @Override public void gameOver(List<Model.player.Player> ranking) {
                    completedAt.set(System.nanoTime());
                }
            });
            BoardView board = new BoardView();
            Stage stage = new Stage();
            Scene scene = new Scene(board.getRoot(), 1080, 850);
            scene.getStylesheets().add(getClass().getResource("/View/ludo.css").toExternalForm());
            stage.setScene(scene);
            stage.setOnCloseRequest(event -> {
                if (!WindowCloseGuard.canClose(scene.getRoot())) event.consume();
            });
            GameController controller = new GameController(board, game);
            AtomicInteger presentations = new AtomicInteger();
            AtomicLong presentedAt = new AtomicLong();
            ResultsController results = new ResultsController(root -> {
                presentations.incrementAndGet();
                presentedAt.set(System.nanoTime());
                scene.setRoot(root);
            }, () -> { }, () -> { }, history);
            results.showWhenOver(controller);
            stage.show();
            button(board.getDiceView().getRoot(), t -> t.startsWith("Roll")).fire();
            return new PendingResultsRun(game, board, stage, controller, results, history,
                    presentations, completedAt, presentedAt);
        });
    }

    private static void closeResultsRun(PendingResultsRun run) throws Exception {
        fx(() -> { run.controller().stop(); run.stage().hide(); return null; });
    }

    /** Exercises the real Alert, including ownership while the Results root is still off screen. */
    private static void answerUnsaved(PendingResultsRun run, String choice, int afterMillis) {
        PauseTransition answer = new PauseTransition(Duration.millis(afterMillis));
        answer.setOnFinished(event -> {
            try {
                Window dialog = Window.getWindows().stream().filter(Window::isShowing)
                        .filter(w -> w.getScene().getRoot() instanceof DialogPane)
                        .findFirst().orElseThrow();
                assertSame(run.stage(), ((Stage) dialog).getOwner());
                DialogPane pane = (DialogPane) dialog.getScene().getRoot();
                assertTrue(pane.getContentText().contains("have not been saved"));
                button(pane, choice::equals).fire();
            } catch (Throwable failure) {
                asyncFailure.set(failure);
                List.copyOf(Window.getWindows()).stream()
                        .filter(w -> w.getScene().getRoot() instanceof DialogPane).forEach(Window::hide);
            }
        });
        answer.play();
    }

    private static void requestResultsWindowClose(PendingResultsRun run) {
        Event.fireEvent(run.stage(), new WindowEvent(run.stage(), WindowEvent.WINDOW_CLOSE_REQUEST));
        assertNull(asyncFailure.get());
    }

    @Test
    void completionSavesWithinOneSecondWithTenThousandRecordsButDisplaysResultsAfterThreeSeconds() throws Exception {
        Path history = resultsFolder.resolve("history.csv");
        new Model.history.HistoryWriter(history).createFileIfNotExists();
        StringBuilder fixture = new StringBuilder(Files.readString(history));
        for (int id = 1; id <= 10_000; id++) {
            fixture.append(id).append(",easy,13/12/2026; 12:00:00,Earlier winner,Earlier runner-up,,,00:01:00\n");
        }
        String original = fixture.toString();
        Files.writeString(history, original);
        PendingResultsRun run = finishingGame(history);
        try {
            waitFor(() -> run.game().isFinished());
            fx(() -> {
                assertSame(run.board().getRoot(), run.stage().getScene().getRoot());
                assertEquals(0, run.presentations().get());
                return null;
            });
            String saved = Files.readString(history);
            long milliseconds = (System.nanoTime() - run.completedAt().get()) / 1_000_000;
            assertTrue(saved.startsWith(original));
            var records = new Model.history.HistoryReader(history).readAll();
            assertEquals(10_001, records.size());
            assertEquals(10_001, records.getFirst().gameID());
            assertEquals(List.of("Green", "Blue"), records.getFirst().rankedNames());
            assertEquals(run.game().duration().toSeconds(), records.getFirst().duration().toSeconds());
            assertTrue(milliseconds < 1000, "Completed game was not saved within one second: " + milliseconds);
            System.out.println("H02/T02: finished game saved with 10000 existing records in " + milliseconds + " ms");
            Thread.sleep(1000);
            assertEquals(0, run.presentations().get());
            waitFor(() -> run.presentations().get() == 1);
            assertTrue(run.presentedAt().get() - run.completedAt().get() >= 3_000_000_000L);
            assertEquals(saved, Files.readString(history), "Presenting the cached result must not save it twice");
            fx(() -> { run.results().show(run.game()); return null; });
            assertEquals(saved, Files.readString(history), "Repeated presentation must not add a duplicate");
        } finally { closeResultsRun(run); }
    }

    @Test
    void failedSaveWarnsOnTheWaitingBoardAndStayPreservesResultsWithoutSwitchingBehindTheDialog() throws Exception {
        Path history = resultsFolder.resolve("history.csv");
        Files.createDirectory(history); // Deterministic write failure on every platform.
        PendingResultsRun run = finishingGame(history);
        try {
            waitFor(() -> run.game().isFinished());
            fx(() -> {
                assertEquals(0, run.presentations().get());
                PauseTransition check = new PauseTransition(Duration.millis(3100));
                check.setOnFinished(event -> {
                    try {
                        assertEquals(0, run.presentations().get());
                        assertSame(run.board().getRoot(), run.stage().getScene().getRoot());
                    } catch (Throwable failure) { asyncFailure.set(failure); }
                });
                check.play();
                answerUnsaved(run, "Stay here", 3400);
                requestResultsWindowClose(run);
                assertTrue(run.stage().isShowing());
                assertEquals(0, run.presentations().get());
                assertEquals(2, run.game().ranking().size());
                return null;
            });
            waitFor(() -> run.presentations().get() == 1);
            fx(() -> {
                assertTrue(run.stage().getScene().getRoot().lookupAll(".label").stream()
                        .filter(javafx.scene.control.Label.class::isInstance)
                        .map(javafx.scene.control.Label.class::cast)
                        .anyMatch(l -> l.getText().contains("could not be saved")));
                answerUnsaved(run, "Stay here", 120);
                requestResultsWindowClose(run); // The same warning still works on Results itself.
                assertTrue(run.stage().isShowing());
                return null;
            });
            assertTrue(Files.isDirectory(history));
        } finally { closeResultsRun(run); }
    }

    @Test
    void retryBeforeResultsAppearSavesExactlyOnceAndClosesWithoutADeferredPresentation() throws Exception {
        Path history = resultsFolder.resolve("history.csv");
        Files.createDirectory(history);
        PendingResultsRun run = finishingGame(history);
        try {
            waitFor(() -> run.game().isFinished());
            Files.delete(history); // The cause of failure has been repaired before the retry.
            fx(() -> {
                answerUnsaved(run, "Retry saving", 120);
                requestResultsWindowClose(run);
                assertFalse(run.stage().isShowing());
                return null;
            });
            String saved = Files.readString(history);
            assertEquals(1, new Model.history.HistoryReader(history).readAll().size());
            Thread.sleep(3300);
            assertEquals(0, run.presentations().get());
            assertEquals(saved, Files.readString(history));
        } finally { closeResultsRun(run); }
    }

    @Test
    void leavingAfterFailedSaveBeforeResultsAppearStopsTheDelayedScreen() throws Exception {
        Path history = resultsFolder.resolve("history.csv");
        Files.createDirectory(history);
        PendingResultsRun run = finishingGame(history);
        try {
            waitFor(() -> run.game().isFinished());
            fx(() -> {
                answerUnsaved(run, "Continue without saving", 120);
                requestResultsWindowClose(run);
                assertFalse(run.stage().isShowing());
                return null;
            });
            Thread.sleep(3300);
            assertEquals(0, run.presentations().get());
            assertTrue(Files.isDirectory(history));
        } finally { closeResultsRun(run); }
    }

    @Test
    void unsuccessfulRetryKeepsTheResultAndOffersStayAgain() throws Exception {
        Path history = resultsFolder.resolve("history.csv");
        Files.createDirectory(history);
        PendingResultsRun run = finishingGame(history);
        try {
            waitFor(() -> run.game().isFinished());
            fx(() -> {
                answerUnsaved(run, "Retry saving", 120);
                answerUnsaved(run, "Stay here", 350);
                requestResultsWindowClose(run);
                assertTrue(run.stage().isShowing());
                assertEquals(2, run.game().ranking().size());
                return null;
            });
            waitFor(() -> run.presentations().get() == 1);
            assertTrue(Files.isDirectory(history));
        } finally { closeResultsRun(run); }
    }

    @Test
    void savedGameCanCloseBeforeResultsAppearWithoutLosingItsRecord() throws Exception {
        Path history = resultsFolder.resolve("history.csv");
        PendingResultsRun run = finishingGame(history);
        try {
            waitFor(() -> run.game().isFinished());
            assertEquals(1, new Model.history.HistoryReader(history).readAll().size());
            fx(() -> {
                requestResultsWindowClose(run); // No unsaved-results Alert should be opened.
                assertFalse(run.stage().isShowing());
                return null;
            });
            Thread.sleep(3300);
            assertEquals(0, run.presentations().get());
            assertEquals(1, new Model.history.HistoryReader(history).readAll().size());
        } finally { closeResultsRun(run); }
    }
}

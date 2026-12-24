package Model.game;

import Model.board.SquareType;
import Model.player.PlayerColor;

import Controller.game.GameController;
import Controller.game.ResultsController;
import Controller.game.WindowCloseGuard;
import View.game.BoardView;
import View.game.DiceView;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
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
    @TempDir Path exitFolder;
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
                // Some events move the piece, and Roll stays disabled until that animation ends (PER-003).
                waitFor(() -> !button(run.board().getDiceView().getRoot(), t -> t.startsWith("Roll")).isDisabled());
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
            View.menu.SetupView setup = new View.menu.SetupView();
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
                dice.setMode(DiceView.Mode.ULTRABOOST);
                assertTrue(dice.getRoot().lookupAll(".label").stream()
                        .filter(javafx.scene.control.Label.class::isInstance)
                        .map(javafx.scene.control.Label.class::cast)
                        .anyMatch(l -> l.isVisible() && l.getText().startsWith("SURPRISE TURN")));
                dice.setMode(DiceView.Mode.HARD);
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

    private static final class ExitBoard extends BoardView {
        BooleanSupplier answer = () -> false;
        int confirmations;

        @Override public boolean confirmLeaveGame() {
            confirmations++;
            return answer.getAsBoolean();
        }
    }

    private record ExitRun(Game game, BoardView board, Stage stage, GameController controller,
                           Path history, AtomicInteger resultScreens) { }

    /** Real results wiring, isolated history, controlled die and first player. */
    private ExitRun exitGame(BoardView board, int face, boolean pieceOnTrack) throws Exception {
        Path history = exitFolder.resolve("history.csv");
        return fx(() -> {
            Game game = new Game(List.of(
                    new Model.player.Player("Green", PlayerColor.GREEN),
                    new Model.player.Player("Blue", PlayerColor.BLUE)),
                    () -> face, new Random(42), new Random() {
                        @Override public int nextInt(int bound) { return 0; }
                    });
            if (pieceOnTrack) {
                var piece = game.players().getFirst().pieces().getFirst();
                var source = game.board().occupancy().entrySet().stream()
                        .filter(e -> e.getValue().contains(piece)).findFirst().orElseThrow().getKey();
                game.board().movePiece(piece, source, game.routes().get(piece.color()).start());
            }
            Stage stage = new Stage();
            Scene scene = new Scene(board.getRoot(), 1080, 850);
            scene.getStylesheets().add(getClass().getResource("/View/ludo.css").toExternalForm());
            stage.setScene(scene);
            // Same dispatch as LudoApp: the currently shown root owns the close decision.
            stage.setOnCloseRequest(event -> {
                if (!WindowCloseGuard.canClose(scene.getRoot())) event.consume();
            });
            GameController controller = new GameController(board, game);
            AtomicInteger screens = new AtomicInteger();
            ResultsController results = new ResultsController(root -> screens.incrementAndGet(),
                    () -> { }, () -> { }, history);
            results.showWhenOver(controller);
            controller.setOnMainMenu(() -> { });
            stage.show();
            return new ExitRun(game, board, stage, controller, history, screens);
        });
    }

    /** Snapshot mutable occupancy too; elapsed time is intentionally allowed to keep increasing. */
    private static List<Object> exitState(Game game) {
        Map<Model.board.Position, List<Model.player.Piece>> occupancy = new HashMap<>();
        game.board().occupancy().forEach((p, pieces) -> occupancy.put(p, List.copyOf(pieces)));
        return List.of(Map.copyOf(occupancy), game.turnManager().currentPlayer(),
                game.turnManager().phase(), List.copyOf(game.legalMoves()), List.copyOf(game.ranking()),
                game.pendingSquareEffect(), game.pendingQuestion(), game.pendingOpponentMove(), game.isFinished());
    }

    private static void closeExitRun(ExitRun run) throws Exception {
        fx(() -> { run.controller().stop(); run.stage().hide(); return null; });
    }

    @Test
    void cancellingWindowClosePreservesTheGameAndStillAllowsRolling() throws Exception {
        ExitBoard board = fx(ExitBoard::new);
        ExitRun run = exitGame(board, 1, false);
        try {
            fx(() -> {
                List<Object> before = exitState(run.game());
                assertFalse(WindowCloseGuard.canClose(board.getRoot()));
                assertEquals(1, board.confirmations);
                assertEquals(before, exitState(run.game()));
                assertEquals(0, run.resultScreens().get());
                assertTrue(button(board.getRoot(), t -> t.startsWith("Roll")).isVisible());
                button(board.getRoot(), t -> t.startsWith("Roll")).fire();
                return null;
            });
            waitFor(() -> run.game().turnManager().currentPlayer().color() == PlayerColor.BLUE);
            assertFalse(Files.exists(run.history()));
        } finally { closeExitRun(run); }
    }

    @Test
    void cancellingWindowClosePreservesTheRollAndSelectableMoves() throws Exception {
        ExitBoard board = fx(ExitBoard::new);
        ExitRun run = exitGame(board, 6, false);
        try {
            fx(() -> { button(board.getRoot(), t -> t.startsWith("Roll")).fire(); return null; });
            waitFor(() -> !button(board.getRoot(), "Back to Main Menu"::equals).isDisabled());
            fx(() -> {
                assertEquals(TurnPhase.WAITING_FOR_MOVE, run.game().turnManager().phase());
                assertEquals(4, run.game().legalMoves().size());
                List<Object> before = exitState(run.game());
                assertFalse(WindowCloseGuard.canClose(board.getRoot()));
                assertEquals(before, exitState(run.game()));
                // The original selectable piece still works through the UI/controller callback.
                Node piece = board.getRoot().lookupAll(".board-piece").stream()
                        .filter(n -> n.getAccessibleText().startsWith("Green piece 1,"))
                        .findFirst().orElseThrow();
                Event.fireEvent(piece, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER,
                        false, false, false, false));
                assertTrue(run.game().board().piecesAt(run.game().routes().get(PlayerColor.GREEN).start())
                        .contains(run.game().players().getFirst().pieces().getFirst()));
                assertEquals(PlayerColor.GREEN, run.game().turnManager().currentPlayer().color());
                assertEquals(TurnPhase.WAITING_FOR_ROLL, run.game().turnManager().phase());
                return null;
            });
            assertFalse(Files.exists(run.history()));
        } finally { closeExitRun(run); }
    }

    @Test
    void leavingDuringTheRollCancelsAutomaticMovementAndDoesNotSaveAnUnfinishedGame() throws Exception {
        ExitBoard board = fx(ExitBoard::new);
        ExitRun run = exitGame(board, 2, true);
        try {
            List<Object> abandoned = fx(() -> {
                button(board.getRoot(), t -> t.startsWith("Roll")).fire();
                assertEquals(TurnPhase.WAITING_FOR_MOVE, run.game().turnManager().phase());
                List<Object> before = exitState(run.game());
                board.answer = () -> true;
                assertTrue(WindowCloseGuard.canClose(board.getRoot()));
                assertEquals(before, exitState(run.game()));
                return before;
            });
            Thread.sleep(1000); // Longer than the dice animation: its callback must be cancelled.
            fx(() -> {
                assertEquals(abandoned, exitState(run.game()));
                assertTrue(button(board.getRoot(), t -> t.startsWith("Roll")).isDisabled());
                assertTrue(WindowCloseGuard.canClose(board.getRoot()));
                assertEquals(1, board.confirmations); // An abandoned controller does not ask again.
                assertEquals(0, run.resultScreens().get());
                return null;
            });
            assertFalse(Files.exists(run.history()));
        } finally { closeExitRun(run); }
    }

    @Test
    void cancellingDuringAModalCloseConfirmationPausesThenResumesTheSameRoll() throws Exception {
        ExitBoard board = fx(ExitBoard::new);
        ExitRun run = exitGame(board, 2, true);
        try {
            fx(() -> {
                button(board.getRoot(), t -> t.startsWith("Roll")).fire();
                List<Object> before = exitState(run.game());
                board.answer = () -> {
                    Object loop = new Object();
                    PauseTransition later = new PauseTransition(Duration.millis(1000));
                    later.setOnFinished(event -> {
                        // Simulate the nested event loop of Alert.showAndWait(), after the
                        // original dice animation would otherwise have auto-moved the piece.
                        try { assertEquals(before, exitState(run.game())); }
                        catch (Throwable failure) { asyncFailure.set(failure); }
                        finally { Platform.exitNestedEventLoop(loop, null); }
                    });
                    later.play();
                    Platform.enterNestedEventLoop(loop);
                    return false;
                };
                assertFalse(WindowCloseGuard.canClose(board.getRoot()));
                assertNull(asyncFailure.get());
                assertEquals(before, exitState(run.game()));
                return null;
            });
            waitFor(() -> run.game().turnManager().currentPlayer().color() == PlayerColor.BLUE);
            fx(() -> {
                var green = run.game().players().getFirst();
                var expected = run.game().routes().get(PlayerColor.GREEN).positions().get(2);
                assertTrue(run.game().board().piecesAt(expected).contains(green.pieces().getFirst()));
                return null;
            });
            assertFalse(Files.exists(run.history()));
        } finally { closeExitRun(run); }
    }

    @Test
    void mainMenuUsesTheSameConfirmationAndDoesNotChangeExistingHistory() throws Exception {
        ExitBoard board = fx(ExitBoard::new);
        ExitRun run = exitGame(board, 1, false);
        new Model.history.HistoryWriter(run.history()).saveRecord(new Model.history.GameRecord(
                Model.Difficulty.EASY, java.time.LocalDateTime.of(2026, 12, 13, 12, 0),
                List.of("Earlier winner", "Earlier runner-up"), java.time.Duration.ofMinutes(1)));
        String history = Files.readString(run.history());
        try {
            fx(() -> {
                AtomicInteger navigation = new AtomicInteger();
                run.controller().setOnMainMenu(navigation::incrementAndGet);
                List<Object> before = exitState(run.game());
                button(board.getRoot(), "Back to Main Menu"::equals).fire();
                assertEquals(0, navigation.get());
                assertEquals(before, exitState(run.game()));
                board.answer = () -> true;
                button(board.getRoot(), "Back to Main Menu"::equals).fire();
                assertEquals(1, navigation.get());
                assertEquals(2, board.confirmations);
                assertEquals(before, exitState(run.game()));
                assertEquals(0, run.resultScreens().get());
                return null;
            });
            assertEquals(history, Files.readString(run.history()));
        } finally { closeExitRun(run); }
    }

    /** The real Alert has safe defaults, and dismissing it is the same as Keep playing. */
    private static void answerLeaveDialog(boolean leave, boolean dismiss) {
        PauseTransition answer = new PauseTransition(Duration.millis(120));
        answer.setOnFinished(event -> {
            Window dialog = Window.getWindows().stream().filter(Window::isShowing)
                    .filter(w -> w.getScene().getRoot() instanceof DialogPane).findFirst().orElseThrow();
            DialogPane pane = (DialogPane) dialog.getScene().getRoot();
            try {
                assertTrue(pane.getContentText().contains("without saving a result"));
                assertTrue(button(pane, "Keep playing"::equals).isDefaultButton());
                assertFalse(button(pane, "Leave game"::equals).isDefaultButton());
                if (dismiss) Event.fireEvent(dialog, new WindowEvent(dialog, WindowEvent.WINDOW_CLOSE_REQUEST));
                else button(pane, (leave ? "Leave game" : "Keep playing")::equals).fire();
            } catch (Throwable failure) {
                asyncFailure.set(failure);
                dialog.hide();
            }
        });
        answer.play();
    }

    @Test
    void realWindowCloseOffersKeepPlayingDialogDismissalAndConfirmedExitWithoutSaving() throws Exception {
        ExitRun run = exitGame(fx(BoardView::new), 1, false);
        try {
            fx(() -> {
                List<Object> before = exitState(run.game());
                for (boolean dismiss : new boolean[]{false, true}) {
                    answerLeaveDialog(false, dismiss);
                    Event.fireEvent(run.stage(), new WindowEvent(run.stage(), WindowEvent.WINDOW_CLOSE_REQUEST));
                    assertNull(asyncFailure.get());
                    assertTrue(run.stage().isShowing());
                    assertEquals(before, exitState(run.game()));
                }
                answerLeaveDialog(true, false);
                Event.fireEvent(run.stage(), new WindowEvent(run.stage(), WindowEvent.WINDOW_CLOSE_REQUEST));
                assertNull(asyncFailure.get());
                assertFalse(run.stage().isShowing());
                assertEquals(before, exitState(run.game()));
                assertEquals(0, run.resultScreens().get());
                return null;
            });
            assertFalse(Files.exists(run.history()));
        } finally { closeExitRun(run); }
    }
}

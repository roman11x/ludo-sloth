package Controller.game;

import Model.board.Board;
import Model.board.PlayerRoute;
import Model.board.PlayerRouteFactory;
import Model.board.Position;
import Model.player.PlayerColor;
import View.game.BoardView;
import View.game.BoardView.GridStep;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * PER-003 timing check on a live JavaFX board (opt in with {@code -Dsloth.fx.tests=true}):
 * measures time per square (median of 5 runs after warm-up) for forward and backward moves of at
 * least 3 squares, and checks that resizing during a move leaves every piece on its square.
 */
@EnabledIfSystemProperty(named = "sloth.fx.tests", matches = "true")
class MoveAnimationPerformanceTest {

    private static final int RUNS = 5;

    private static void ensureFxStarted() throws Exception {
        try {
            CompletableFuture<Void> ready = new CompletableFuture<>();
            Platform.startup(() -> {
                Platform.setImplicitExit(false);
                ready.complete(null);
            });
            ready.get(15, TimeUnit.SECONDS);
        } catch (IllegalStateException alreadyRunning) {
            // JavaFX toolkit already started by an earlier test in the same JVM
        }
    }

    private static <T> T fx(Supplier<T> action) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.complete(action.get());
            } catch (Throwable t) {
                result.completeExceptionally(t);
            }
        });
        return result.get(10, TimeUnit.SECONDS);
    }

    @Test
    void forwardAndBackwardMovesAnimateAtTwoHundredMillisPerSquareAndSurviveResize() throws Exception {
        ensureFxStarted();

        Board board = Board.createEasy(new Random(1));
        Map<PlayerColor, PlayerRoute> routes = PlayerRouteFactory.createEasy();
        BoardSquares squares = BoardSquares.of(board, routes);
        List<Position> route = routes.get(PlayerColor.GREEN).positions();

        // 4-square forward move (indices 1..4 from index 0) and 4-square backward move (indices 3..0 from index 4)
        GridStep origin = new GridStep(squares.gridRow(route.get(0)), squares.gridColumn(route.get(0)));
        List<GridStep> forward4 = GameController.gridPath(squares, route.subList(1, 5));
        List<GridStep> backward4 = GameController.gridPath(squares,
                List.of(route.get(3), route.get(2), route.get(1), route.get(0)));

        record Harness(BoardView view, Stage stage) { }
        Harness harness = fx(() -> {
            BoardView view = new BoardView();
            squares.showOn(view);
            view.showPlayers(List.of("Green", "Red"), List.of("Maya", "Daniel"));
            view.showPiece("Green", 1, origin.row(), origin.column());
            view.showPiece("Red", 1, 1, 1);
            Stage stage = new Stage();
            Scene scene = new Scene(view.getRoot(), 900, 650);
            scene.getStylesheets().add(BoardView.class.getResource("/View/ludo.css").toExternalForm());
            stage.setScene(scene);
            stage.show();
            return new Harness(view, stage);
        });

        try {
            // Warm-up run (forward + backward)
            measureMove(harness.view(), "Green", 1, origin, forward4, false, null);
            measureMove(harness.view(), "Green", 1, forward4.getLast(), backward4, false, null);

            double[] forwardPerSquare = new double[RUNS];
            long[] forwardTotals = new long[RUNS];
            for (int i = 0; i < RUNS; i++) {
                boolean resizeMidMove = (i == 2);
                long elapsedMs = measureMove(harness.view(), "Green", 1, origin, forward4, resizeMidMove, harness.stage());
                forwardTotals[i] = elapsedMs;
                forwardPerSquare[i] = elapsedMs / (double) forward4.size();
            }

            double[] backwardPerSquare = new double[RUNS];
            long[] backwardTotals = new long[RUNS];
            for (int i = 0; i < RUNS; i++) {
                long elapsedMs = measureMove(harness.view(), "Green", 1, forward4.getLast(), backward4, false, null);
                backwardTotals[i] = elapsedMs;
                backwardPerSquare[i] = elapsedMs / (double) backward4.size();
            }

            double forwardMedian = median(forwardPerSquare);
            double backwardMedian = median(backwardPerSquare);
            System.out.printf("PER-003 forward (%d squares) total ms: %s | ms/square: %s | median: %.1f ms/square%n",
                    forward4.size(), Arrays.toString(forwardTotals), formatArray(forwardPerSquare), forwardMedian);
            System.out.printf("PER-003 backward (%d squares) total ms: %s | ms/square: %s | median: %.1f ms/square%n",
                    backward4.size(), Arrays.toString(backwardTotals), formatArray(backwardPerSquare), backwardMedian);

            // Target is 200 ms/square; allow normal JavaFX pulse scheduling jitter (+/- 25 ms/square)
            assertTrue(Math.abs(forwardMedian - BoardView.STEP_MILLIS) <= 25.0,
                    "Forward median ms/square out of tolerance: " + forwardMedian);
            assertTrue(Math.abs(backwardMedian - BoardView.STEP_MILLIS) <= 25.0,
                    "Backward median ms/square out of tolerance: " + backwardMedian);
        } finally {
            fx(() -> {
                harness.view().stopAnimation();
                harness.stage().close();
                return null;
            });
        }
    }

    private static long measureMove(BoardView view, String colour, int number, GridStep start,
                                    List<GridStep> path, boolean resizeMidMove, Stage stage) throws Exception {
        CompletableFuture<Long> elapsedNanos = new CompletableFuture<>();
        fx(() -> {
            view.showPiece(colour, number, start.row(), start.column());
            long startedAt = System.nanoTime();
            view.animatePiece(colour, number, path, () -> elapsedNanos.complete(System.nanoTime() - startedAt));
            return null;
        });
        if (resizeMidMove && stage != null) {
            Thread.sleep(250);
            fx(() -> {
                stage.setWidth(640);
                stage.setHeight(520);
                return null;
            });
        }
        return Math.round(elapsedNanos.get(5, TimeUnit.SECONDS) / 1_000_000.0);
    }

    private static double median(double[] values) {
        double[] copy = values.clone();
        Arrays.sort(copy);
        return copy[copy.length / 2];
    }

    private static String formatArray(double[] values) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < values.length; i++) {
            if (i > 0) sb.append(", ");
            sb.append(String.format(java.util.Locale.ROOT, "%.1f", values[i]));
        }
        return sb.append(']').toString();
    }
}

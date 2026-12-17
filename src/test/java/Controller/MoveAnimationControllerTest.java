package Controller;

import Model.board.Board;
import Model.board.PlayerRoute;
import Model.board.PlayerRouteFactory;
import Model.board.Position;
import Model.game.Game;
import Model.game.GameListener;
import Model.game.MoveCandidate;
import Model.player.Piece;
import Model.player.Player;
import Model.player.PlayerColor;
import View.BoardView.GridStep;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pure non-JavaFX JUnit tests for PER-003 Controller logic: translating forward, backward and
 * single-square relocation paths into plain {@link GridStep}s, and sequencing post-move events
 * behind movement animations.
 */
class MoveAnimationControllerTest {

    @Test
    void forwardMoveHandsEverySquareInOrderWithEasyOffset() {
        int[] rolls = {6, 4};
        int[] index = {0};
        Game game = new Game(
                List.of(new Player("Green", PlayerColor.GREEN), new Player("Red", PlayerColor.RED)),
                () -> rolls[index[0]++],
                new Random(1),
                new Random() {
                    @Override public int nextInt(int bound) { return 0; }
                });
        BoardSquares squares = BoardSquares.of(game.board(), game.routes());
        PlayerRoute greenRoute = game.routes().get(PlayerColor.GREEN);

        List<List<GridStep>> handedToView = new ArrayList<>();
        game.addListener(new GameListener() {
            @Override
            public void pieceMoved(Player player, MoveCandidate move) {
                handedToView.add(GameController.gridPath(squares, move.path()));
            }
        });

        // Roll 6: leave Castle onto Start (1-square relocation)
        game.roll();
        game.play(game.players().getFirst().pieces().getFirst());

        // Extra roll after 6 -> roll 4: 4-square forward path along Green's route
        game.roll();
        game.play(game.players().getFirst().pieces().getFirst());

        assertEquals(2, handedToView.size());
        Position start = greenRoute.start();
        assertEquals(List.of(new GridStep(start.row() - 2, start.column() - 2)), handedToView.get(0));

        List<Position> expectedPositions = greenRoute.positions().subList(1, 5);
        List<GridStep> expectedForward = expectedPositions.stream()
                .map(p -> new GridStep(p.row() - 2, p.column() - 2))
                .toList();
        assertEquals(4, handedToView.get(1).size());
        assertEquals(expectedForward, handedToView.get(1));
    }

    @Test
    void backwardMoveHandsEveryVisitedSquareInReverseRouteOrder() {
        Board board = Board.createMedium(new Random(3));
        Map<PlayerColor, PlayerRoute> routes = PlayerRouteFactory.createMedium();
        BoardSquares squares = BoardSquares.of(board, routes);
        List<Position> route = routes.get(PlayerColor.RED).positions();

        // Piece at route index 6 moving 3 squares backward visits indices 5, 4, 3 in that order
        Piece piece = new Piece(PlayerColor.RED, 1);
        MoveCandidate backward = new MoveCandidate(
                piece,
                route.get(6),
                List.of(route.get(5), route.get(4), route.get(3)));

        List<GridStep> steps = GameController.gridPath(squares, backward.path());
        assertEquals(List.of(
                new GridStep(route.get(5).row() - 1, route.get(5).column() - 1),
                new GridStep(route.get(4).row() - 1, route.get(4).column() - 1),
                new GridStep(route.get(3).row() - 1, route.get(3).column() - 1)),
                steps);
    }

    @Test
    void oneSquareTransfersAndCapturesHandSingleStepWithoutInventingARoute() {
        Board board = Board.createHard(new Random(5));
        Map<PlayerColor, PlayerRoute> routes = PlayerRouteFactory.createHard();
        BoardSquares squares = BoardSquares.of(board, routes);
        PlayerRoute blueRoute = routes.get(PlayerColor.BLUE);

        // Surprise "Straight to Finish" transfer from shared track to Finish: path has 1 square
        Piece bluePiece = new Piece(PlayerColor.BLUE, 2);
        MoveCandidate toFinish = new MoveCandidate(
                bluePiece,
                blueRoute.positions().get(10),
                List.of(blueRoute.finish()));
        List<GridStep> finishSteps = GameController.gridPath(squares, toFinish.path());
        assertEquals(1, finishSteps.size());
        assertEquals(new GridStep(blueRoute.finish().row(), blueRoute.finish().column()), finishSteps.getFirst());

        // Captured piece returning to its Castle slot: single relocation step
        Position castleSlot = new Position(0, 18);
        List<GridStep> captureSteps = GameController.relocationPath(squares, castleSlot);
        assertEquals(List.of(new GridStep(0, 18)), captureSteps);
    }

    @Test
    void rejectsEmptyPath() {
        BoardSquares squares = BoardSquares.of(Board.createEasy(new Random(1)), PlayerRouteFactory.createEasy());
        assertThrows(IllegalArgumentException.class, () -> GameController.gridPath(squares, List.of()));
    }

    @Test
    void captureAndFollowUpEventsWaitForPrecedingMoveAnimationsInOrder() {
        MoveStepQueue queue = new MoveStepQueue();
        List<String> log = new ArrayList<>();
        AtomicReference<Runnable> finishAttackerMove = new AtomicReference<>();
        AtomicReference<Runnable> finishCaptureMove = new AtomicReference<>();

        queue.enqueue(done -> {
            log.add("attacker-start");
            finishAttackerMove.set(() -> {
                log.add("attacker-arrived");
                done.run();
            });
        });
        queue.enqueue(done -> {
            log.add("capture-start");
            finishCaptureMove.set(() -> {
                log.add("capture-arrived");
                done.run();
            });
        });
        queue.enqueue(done -> {
            log.add("dialog-opened");
            done.run();
        });
        queue.enqueue(done -> {
            log.add("turn-passed");
            done.run();
        });

        // While attacker is moving, neither capture nor dialog nor turn change has happened
        assertTrue(queue.isRunning());
        assertEquals(List.of("attacker-start"), log);

        // Attacker arrives -> capture relocation starts immediately, dialog still waits
        finishAttackerMove.get().run();
        assertTrue(queue.isRunning());
        assertEquals(List.of("attacker-start", "attacker-arrived", "capture-start"), log);

        // Captured piece arrives at Castle -> follow-up events run in order
        finishCaptureMove.get().run();
        assertFalse(queue.isRunning());
        assertEquals(List.of(
                "attacker-start",
                "attacker-arrived",
                "capture-start",
                "capture-arrived",
                "dialog-opened",
                "turn-passed"), log);
    }

    @Test
    void stoppingQueueDuringMoveCancelsPendingFollowUpEvents() {
        MoveStepQueue queue = new MoveStepQueue();
        List<String> log = new ArrayList<>();
        AtomicReference<Runnable> finishMove = new AtomicReference<>();

        queue.enqueue(done -> {
            log.add("move-start");
            finishMove.set(done);
        });
        queue.enqueue(done -> {
            log.add("should-not-run");
            done.run();
        });

        assertTrue(queue.isRunning());
        queue.stop();
        assertFalse(queue.isRunning());

        // Even if an old callback fires after stop, nothing else executes
        finishMove.get().run();
        assertEquals(List.of("move-start"), log);
    }
}

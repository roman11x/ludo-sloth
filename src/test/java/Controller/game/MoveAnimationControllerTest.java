package Controller.game;

import Model.Difficulty;
import Model.board.Board;
import Model.board.PlayerRoute;
import Model.board.PlayerRouteFactory;
import Model.board.Position;
import Model.board.SquareType;
import Model.game.Game;
import Model.game.GameBuilder;
import Model.game.GameListener;
import Model.game.MoveCandidate;
import Model.game.PendingOpponentMove;
import Model.game.PendingSurpriseEffect;
import Model.player.Piece;
import Model.player.Player;
import Model.player.PlayerColor;
import Model.question.Question;
import Model.question.StubQuestionBank;
import View.game.BoardView.GridStep;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.IntConsumer;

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
        Game game = new GameBuilder(
                List.of(new Player("Green", PlayerColor.GREEN), new Player("Red", PlayerColor.RED)))
                .standardDie(() -> rolls[index[0]++])
                .boardRandom(new Random(1))
                .firstPlayerStarts()
                .build();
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

    @Test
    void throwingStepResetsRunningStateReportsExceptionAndKeepsQueueUsable() {
        MoveStepQueue queue = new MoveStepQueue();
        List<String> log = new ArrayList<>();
        AtomicReference<Runnable> staleCallback = new AtomicReference<>();

        IllegalStateException direct = assertThrows(IllegalStateException.class, () -> queue.enqueue(done -> {
            staleCallback.set(done);
            throw new IllegalStateException("step failed");
        }));
        assertEquals("step failed", direct.getMessage());
        assertFalse(queue.isRunning(), "Queue must not stay running after a step throws");

        // A stale callback captured before the exception must not re-enter drain
        staleCallback.get().run();
        assertFalse(queue.isRunning());

        // Queue remains usable after a direct failure, and also recovers when a queued follow-up throws
        AtomicReference<Runnable> finishFirstMove = new AtomicReference<>();
        queue.enqueue(done -> {
            log.add("first-move-start");
            finishFirstMove.set(done);
        });
        assertTrue(queue.isRunning());
        queue.enqueue(done -> {
            log.add("failing-follow-up");
            throw new IllegalArgumentException("follow-up failed");
        });

        IllegalArgumentException queued = assertThrows(IllegalArgumentException.class,
                () -> finishFirstMove.get().run());
        assertEquals("follow-up failed", queued.getMessage());
        assertFalse(queue.isRunning(), "Queue must unlock after a queued follow-up step throws");

        queue.enqueue(done -> {
            log.add("next-turn-move");
            done.run();
        });
        assertFalse(queue.isRunning());
        assertEquals(List.of("first-move-start", "failing-follow-up", "next-turn-move"), log);
    }

    @Test
    void finishedCloseGuardPausesWinningMoveAndQueuedGameOverUntilPlayerDecides() {
        MoveStepQueue queue = new MoveStepQueue();
        List<String> log = new ArrayList<>();
        AtomicReference<Runnable> finishWinningMove = new AtomicReference<>();
        AtomicBoolean stopped = new AtomicBoolean(false);
        AtomicBoolean movePaused = new AtomicBoolean(false);
        AtomicInteger moveResumed = new AtomicInteger();
        AtomicInteger delayResumed = new AtomicInteger();

        queue.enqueue(done -> {
            log.add("winning-move-start");
            finishWinningMove.set(() -> {
                log.add("winning-move-finished");
                done.run();
            });
        });
        queue.enqueue(done -> {
            log.add("show-game-over-and-schedule-results");
            done.run();
        });

        // Player clicks X while winning move is still animating (resultsDelay has not started yet),
        // then clicks Stay even though the move's finish callback fired while the dialog was open.
        boolean closedWhenStaying = GameController.confirmFinishedClose(
                () -> {
                    assertTrue(movePaused.get(), "Board move animation must be paused while dialog is open");
                    finishWinningMove.get().run();
                    assertEquals(List.of("winning-move-start", "winning-move-finished"), log,
                            "Queued gameOver/results must stay paused while the confirmation dialog is open");
                    return false;
                },
                stopped::get,
                () -> {
                    stopped.set(true);
                    queue.stop();
                },
                () -> {
                    movePaused.set(true);
                    return true;
                },
                () -> {
                    movePaused.set(false);
                    moveResumed.incrementAndGet();
                },
                queue,
                () -> false,
                delayResumed::incrementAndGet);

        assertFalse(closedWhenStaying);
        assertFalse(stopped.get());
        assertEquals(1, moveResumed.get());
        assertEquals(0, delayResumed.get(), "resultsDelay was not running yet, so it must not be played early");
        assertFalse(queue.isRunning());
        assertEquals(List.of("winning-move-start", "winning-move-finished", "show-game-over-and-schedule-results"), log);

        // Now repeat on a fresh winning move where the player chooses Leave: queued gameOver never runs.
        MoveStepQueue leaveQueue = new MoveStepQueue();
        List<String> leaveLog = new ArrayList<>();
        AtomicReference<Runnable> finishSecondMove = new AtomicReference<>();
        leaveQueue.enqueue(done -> {
            leaveLog.add("winning-move-start");
            finishSecondMove.set(done);
        });
        leaveQueue.enqueue(done -> {
            leaveLog.add("show-game-over");
            done.run();
        });

        boolean closedWhenLeaving = GameController.confirmFinishedClose(
                () -> {
                    finishSecondMove.get().run();
                    return true;
                },
                stopped::get,
                () -> {
                    stopped.set(true);
                    leaveQueue.stop();
                },
                () -> true,
                moveResumed::incrementAndGet,
                leaveQueue,
                () -> false,
                delayResumed::incrementAndGet);

        assertTrue(closedWhenLeaving);
        assertTrue(stopped.get());
        assertEquals(1, moveResumed.get(), "Stopped game must not resume board animation");
        assertEquals(List.of("winning-move-start"), leaveLog);
    }

    @Test
    void mainMenuStaysDisabledDuringMoveAndCaptureFollowingAnAnsweredQuestion() {
        Game game = null;
        int questionIndex = -1;
        int steps = 0;
        for (int seedAttempt = 0; seedAttempt < 50 && questionIndex < 0; seedAttempt++) {
            Game candidate = new Game(
                    List.of(new Player("Green", PlayerColor.GREEN), new Player("Red", PlayerColor.RED)),
                    Difficulty.MEDIUM,
                    new StubQuestionBank());
            Player starter = candidate.turnManager().currentPlayer();
            List<Position> route = candidate.routes().get(starter.color()).positions();
            for (int i = 10; i < route.size() - 10; i++) {
                var sq = candidate.board().squareAt(route.get(i));
                if (sq.type() == SquareType.QUESTION) {
                    int s = sq.questionDifficulty().steps();
                    if (candidate.board().squareAt(route.get(i + s)).type() == SquareType.NORMAL) {
                        game = candidate;
                        questionIndex = i;
                        steps = s;
                        break;
                    }
                }
            }
        }
        assertNotNull(game, "Medium board must contain a question square followed by a plain path square");

        final Game activeGame = game;
        Player activePlayer = activeGame.turnManager().currentPlayer();
        Player opponent = activeGame.players().stream()
                .filter(p -> !p.equals(activePlayer))
                .findFirst().orElseThrow();
        List<Position> route = activeGame.routes().get(activePlayer.color()).positions();
        Position questionPos = route.get(questionIndex);
        Position postQuestionPos = route.get(questionIndex + steps);

        MoveStepQueue queue = new MoveStepQueue();
        AtomicBoolean effectResolving = new AtomicBoolean(false);
        List<Boolean> mainMenuOnPieceMoved = new ArrayList<>();
        List<Boolean> mainMenuOnPieceCaptured = new ArrayList<>();
        AtomicReference<Runnable> finishAnimation = new AtomicReference<>();
        AtomicReference<Question> shownQuestion = new AtomicReference<>();
        AtomicReference<IntConsumer> answerCallback = new AtomicReference<>();
        AtomicReference<Runnable> feedbackContinue = new AtomicReference<>();

        SquareEffectController.Screen fakeScreen = new SquareEffectController.Screen() {
            @Override public void surprise(PendingSurpriseEffect effect, Runnable onContinue) { }
            @Override public void opponents(PendingSurpriseEffect effect, PendingOpponentMove choice,
                                            List<Player> offered, IntConsumer onChoose) { }
            @Override public void pieces(PendingSurpriseEffect effect, PendingOpponentMove choice,
                                         IntConsumer onChoose) { }
            @Override public void cancelled(PendingSurpriseEffect effect, int roll, Runnable onContinue) { }
            @Override public void question(Player player, Question question, IntConsumer onAnswer) {
                shownQuestion.set(question);
                answerCallback.set(onAnswer);
            }
            @Override public void feedback(boolean correct, int correctNumber, String nextStep, Runnable onContinue) {
                feedbackContinue.set(onContinue);
            }
            @Override public void close() { }
        };
        SquareEffectController effects = new SquareEffectController(
                activeGame,
                fakeScreen,
                () -> effectResolving.set(true),
                () -> effectResolving.set(false),
                false);

        activeGame.addListener(new GameListener() {
            @Override
            public void pieceMoved(Player player, MoveCandidate move) {
                queue.enqueue(next -> {
                    mainMenuOnPieceMoved.add(GameController.canUseMainMenu(activeGame, effectResolving.get()));
                    finishAnimation.set(next);
                });
            }

            @Override
            public void pieceCaptured(Player owner, Piece piece, Position castleSlot) {
                queue.enqueue(next -> {
                    mainMenuOnPieceCaptured.add(GameController.canUseMainMenu(activeGame, effectResolving.get()));
                    finishAnimation.set(next);
                });
            }

            @Override
            public void questionRequired(long effectId, Player player, Piece piece, Question question) {
                queue.enqueue(next -> {
                    effects.questionRequired(effectId, player, piece, question);
                    next.run();
                });
            }

            @Override
            public void turnPassed(Player next) {
                queue.enqueue(done -> {
                    effects.turnPassed(next);
                    done.run();
                });
            }
        });

        // Place activePlayer's four pieces within Medium roll range (2..9) behind questionPos and roll onto it
        int[] offsets = {4, 5, 6, 7};
        for (int attempt = 0; attempt < 200 && shownQuestion.get() == null; attempt++) {
            if (activeGame.turnManager().currentPlayer().equals(activePlayer)) {
                for (int p = 0; p < 4; p++) {
                    Piece piece = activePlayer.pieces().get(p);
                    Position current = findPiece(activeGame, piece);
                    Position target = route.get(questionIndex - offsets[p]);
                    if (!current.equals(target)) {
                        activeGame.board().movePiece(piece, current, target);
                    }
                }
            }
            activeGame.roll();
            List<MoveCandidate> legal = activeGame.legalMoves();
            if (!legal.isEmpty()) {
                MoveCandidate chosenMove = legal.stream()
                        .filter(m -> m.destination().equals(questionPos))
                        .findFirst()
                        .orElseGet(() -> legal.stream()
                                .filter(m -> {
                                    SquareType type = activeGame.board().squareAt(m.destination()).type();
                                    return type != SquareType.QUESTION && type != SquareType.SURPRISE;
                                })
                                .findFirst()
                                .orElse(legal.getFirst()));
                mainMenuOnPieceMoved.clear();
                mainMenuOnPieceCaptured.clear();
                activeGame.play(chosenMove.piece());
                // Complete any animations queued by this dice move
                while (queue.isRunning()) {
                    Runnable stepDone = finishAnimation.getAndSet(null);
                    assertNotNull(stepDone);
                    if (chosenMove.destination().equals(questionPos) && mainMenuOnPieceMoved.size() == 1) {
                        // During the ordinary dice move onto the question square, Main Menu is enabled
                        assertEquals(List.of(true), mainMenuOnPieceMoved);
                    }
                    stepDone.run();
                }
            }
        }
        assertNotNull(shownQuestion.get(), "Piece must land on the target question square");
        assertTrue(effectResolving.get(), "Question dialog must lock effectResolving");
        assertFalse(GameController.canUseMainMenu(activeGame, effectResolving.get()));

        // Place an opponent piece on the forward destination so the post-question move also captures
        Piece victim = opponent.pieces().getFirst();
        activeGame.board().movePiece(victim, findPiece(activeGame, victim), postQuestionPos);

        mainMenuOnPieceMoved.clear();
        mainMenuOnPieceCaptured.clear();
        answerCallback.get().accept(shownQuestion.get().correctIndex() + 1);
        feedbackContinue.get().run();

        // 1) Post-question pieceMoved animation is now running while effectResolving is still true
        assertTrue(queue.isRunning());
        assertTrue(effectResolving.get());
        assertEquals(List.of(false), mainMenuOnPieceMoved,
                "Main Menu must stay disabled during the move that follows an answered question");

        // 2) Finish pieceMoved -> pieceCaptured relocation starts; effectResolving is still true
        finishAnimation.getAndSet(null).run();
        assertTrue(queue.isRunning());
        assertTrue(effectResolving.get());
        assertEquals(List.of(false), mainMenuOnPieceCaptured,
                "Main Menu must stay disabled during a capture triggered by an effect move");

        // 3) Finish pieceCaptured -> turnPassed unlocks effectResolving, restoring Main Menu availability
        finishAnimation.getAndSet(null).run();
        assertFalse(queue.isRunning());
        assertFalse(effectResolving.get());
        assertTrue(GameController.canUseMainMenu(activeGame, effectResolving.get()));
    }

    private static Position findPiece(Game game, Piece piece) {
        return game.board().occupancy().entrySet().stream()
                .filter(entry -> entry.getValue().contains(piece))
                .map(Map.Entry::getKey)
                .findFirst()
                .orElseThrow();
    }
}

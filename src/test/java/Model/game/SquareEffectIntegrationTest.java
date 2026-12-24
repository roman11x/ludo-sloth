package Model.game;

import Model.Difficulty;
import Model.board.Board;
import Model.board.CopiedLayout;
import Model.board.MediumLayout;
import Model.board.PlayerRouteFactory;
import Model.board.Position;
import Model.board.Square;
import Model.board.SquareColor;
import Model.board.SquareStatus;
import Model.board.SquareType;
import Model.dice.Die;
import Model.player.Piece;
import Model.player.Player;
import Model.player.PlayerColor;
import Model.question.Question;
import Model.question.QuestionBank;
import Model.question.QuestionDifficulty;
import Model.question.QuestionPicker;

import Controller.game.SquareEffectController;
import org.junit.jupiter.api.Test;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntConsumer;
import static org.junit.jupiter.api.Assertions.*;

class SquareEffectIntegrationTest {
    static final Piece GREEN = new Piece(PlayerColor.GREEN, 1);
    static final Piece RED = new Piece(PlayerColor.RED, 1);

    static final class Screen implements SquareEffectController.Screen {
        String page;
        PendingSurpriseEffect selected;
        PendingOpponentMove choice;
        List<Player> offered;
        Question question;
        boolean correct;
        int correctNumber;
        Runnable next;
        IntConsumer choose;
        int shows;
        @Override public void surprise(PendingSurpriseEffect effect, Runnable next) {
            page = "event"; selected = effect; this.next = next; shows++;
        }
        @Override public void opponents(PendingSurpriseEffect effect, PendingOpponentMove choice, List<Player> offered, IntConsumer choose) {
            page = "opponents"; selected = effect; this.choice = choice; this.offered = offered; this.choose = choose; shows++;
        }
        @Override public void pieces(PendingSurpriseEffect effect, PendingOpponentMove choice, IntConsumer choose) {
            page = "pieces"; selected = effect; this.choice = choice; this.choose = choose; shows++;
        }
        @Override public void cancelled(PendingSurpriseEffect effect, int roll, Runnable next) {
            page = "cancelled"; selected = effect; this.next = next; shows++;
        }
        @Override public void question(Player player, Question question, IntConsumer answer) {
            page = "question"; this.question = question; choose = answer; shows++;
        }
        @Override public void feedback(boolean correct, int correctNumber, String nextStep, Runnable next) {
            page = "feedback"; this.correct = correct; this.correctNumber = correctNumber; this.next = next; shows++;
        }
        @Override public void close() { }
    }

    static final class Fixture {
        final Game game;
        final AtomicInteger draws = new AtomicInteger(), standardCalls = new AtomicInteger(), boostCalls = new AtomicInteger();
        final Screen screen = new Screen();
        final AtomicInteger locks = new AtomicInteger(), unlocks = new AtomicInteger();
        SquareEffectController controller;
        Fixture(int count, Map<Integer, SquareType> specials, int[] standardFaces, int... events) {
            var routes = PlayerRouteFactory.createMedium();
            var path = routes.get(PlayerColor.GREEN).positions();
            Board board = new CopiedLayout(new MediumLayout()) {
                @Override protected void placeSpecialSquares(Square[][] s, Random random) {
                    specials.forEach((index, type) -> {
                        Position p = path.get(index);
                        defineSquare(s, p.row(), p.column(), type, SquareColor.NEUTRAL, SquareStatus.ACTIVE,
                                type == SquareType.QUESTION ? QuestionDifficulty.EASY : null);
                    });
                }
            }.build(new Random(42));
            var values = new ArrayDeque<Integer>();
            for (int face : standardFaces) values.add(face);
            Die standard = () -> { standardCalls.incrementAndGet(); assertFalse(values.isEmpty()); return values.removeFirst(); };
            var eventValues = new ArrayDeque<Integer>();
            for (int event : events) eventValues.add(event);
            SurpriseEventSelector selector = new SurpriseEventSelector(new Random() {
                @Override public int nextInt(int bound) {
                    assertEquals(100, bound); draws.incrementAndGet();
                    assertFalse(eventValues.isEmpty(), "Unexpected repeat Surprise draw");
                    return eventValues.removeFirst();
                }
            });
            List<PlayerColor> colors = count == 2 ? List.of(PlayerColor.GREEN, PlayerColor.RED)
                    : List.of(PlayerColor.GREEN, PlayerColor.YELLOW, PlayerColor.RED);
            QuestionBank bank = () -> List.of(new Question("Test question", List.of("A", "B", "C", "D"), 0, QuestionDifficulty.EASY));
            game = new GameBuilder(colors.stream().map(c -> new Player(c.name(), c)).toList())
                    .difficulty(Difficulty.MEDIUM).standardDie(standard)
                    .boostDie(() -> { boostCalls.incrementAndGet(); return 2; }).ultraBoostDie(() -> 2)
                    .firstPlayerStarts().board(board, routes).nanoTime(() -> 0L)
                    .questions(new QuestionPicker(bank, new Random(42))).surpriseEvents(selector).build();
            controller = new SquareEffectController(game, screen, locks::incrementAndGet, unlocks::incrementAndGet);
        }
        Position at(int index) { return game.routes().get(PlayerColor.GREEN).positions().get(index); }
        Position location(Piece piece) {
            return game.board().occupancy().entrySet().stream().filter(e -> e.getValue().contains(piece))
                    .map(Map.Entry::getKey).findFirst().orElseThrow();
        }
        void move(Piece piece, Position to) { game.board().movePiece(piece, location(piece), to); }
        void land(int source) { move(GREEN, at(source)); game.roll(); game.play(GREEN); }
        long id() { return game.pendingSquareEffect().orElseThrow().id(); }
    }

    @Test
    void allSixEventsReachTheControllerAndExecuteOnlyAfterTheirRequiredInput() {
        for (int input : new int[]{0, 10, 20, 30, 60, 90}) {
            Fixture f = new Fixture(2, Map.of(6, SquareType.SURPRISE), new int[]{1, 5}, input);
            var redPath = f.game.routes().get(PlayerColor.RED).positions();
            f.move(RED, redPath.get(7));
            f.land(5);
            assertEquals(1, f.draws.get());
            assertEquals(TurnPhase.WAITING_FOR_EFFECT, f.game.turnManager().phase());
            assertEquals(f.at(6), f.location(GREEN));
            assertEquals(0, f.unlocks.get());
            if (input == 10) {
                assertEquals("opponents", f.screen.page);
                assertEquals(1, f.standardCalls.get());
                f.screen.choose.accept(0);
                assertEquals("pieces", f.screen.page);
                assertEquals(5, f.screen.choice.roll());
                f.screen.choose.accept(1);
                assertEquals(redPath.get(4), f.location(RED));
            } else {
                assertEquals("event", f.screen.page);
                Runnable next = f.screen.next;
                next.run();
                var after = f.game.board().occupancy();
                next.run();
                assertEquals(after, f.game.board().occupancy(), "Repeated Continue is ignored");
                if (input == 0) assertEquals(f.game.routes().get(PlayerColor.GREEN).finish(), f.location(GREEN));
                if (input == 20) assertEquals(SquareType.CASTLE, f.game.board().squareAt(f.location(GREEN)).type());
                if (input == 30) assertEquals(f.at(3), f.location(GREEN));
                if (input == 90) assertTrue(f.game.turnManager().isUltraBoostTurn());
            }
            assertTrue(f.game.pendingSquareEffect().isEmpty());
            assertEquals(1, f.unlocks.get());
            assertEquals(1, f.draws.get());
        }
    }

    @Test
    void cachedSelectionSurvivesRepeatedReadsAndControllerReopening() {
        Fixture f = new Fixture(2, Map.of(6, SquareType.SURPRISE), new int[]{1}, 20);
        f.land(5);
        var selected = f.screen.selected;
        Runnable old = f.screen.next;
        for (int i = 0; i < 5; i++) assertSame(selected, f.game.prepareSurpriseEffect(f.id()));
        f.controller.stop();
        Screen reopened = new Screen();
        var controller = new SquareEffectController(f.game, reopened, f.locks::incrementAndGet, f.unlocks::incrementAndGet);
        assertSame(selected, reopened.selected);
        old.run();
        assertEquals(f.at(6), f.location(GREEN));
        assertEquals(1, f.draws.get());
        reopened.next.run();
        assertEquals(SquareType.CASTLE, f.game.board().squareAt(f.location(GREEN)).type());
        controller.stop();
    }

    @Test
    void retargetingUsesTheSameRollAndOldScreenCallbacksCannotChooseAgain() {
        Fixture f = new Fixture(3, Map.of(6, SquareType.SURPRISE), new int[]{1, 5}, 10);
        f.move(RED, f.game.routes().get(PlayerColor.RED).positions().get(7));
        f.land(5);
        IntConsumer firstChoice = f.screen.choose;
        firstChoice.accept(0); // Yellow has no legal piece.
        assertEquals(List.of(PlayerColor.RED), f.screen.offered.stream().map(Player::color).toList());
        assertEquals(5, f.screen.choice.roll());
        firstChoice.accept(1); // Old screen, now ignored.
        assertEquals(PlayerColor.YELLOW, f.game.pendingOpponentMove().orElseThrow().selectedOpponent().color());
        f.screen.choose.accept(0);
        assertEquals("pieces", f.screen.page);
        assertEquals(2, f.standardCalls.get());
        f.screen.choose.accept(1);
        assertTrue(f.game.pendingSquareEffect().isEmpty());
        assertEquals(1, f.boostCalls.get());
        assertEquals(1, f.draws.get());
    }

    @Test
    void cancellationWaitsForContinueAndCanBeReopenedWithoutDrawingOrPassingEarly() {
        Fixture f = new Fixture(2, Map.of(6, SquareType.SURPRISE), new int[]{1, 6}, 10);
        f.land(5);
        f.screen.choose.accept(0);
        assertEquals("cancelled", f.screen.page);
        assertEquals(TurnPhase.WAITING_FOR_EFFECT, f.game.turnManager().phase());
        assertEquals(6, f.game.opponentCancellationRoll().orElseThrow());
        assertThrows(IllegalStateException.class, f.game::roll);
        assertThrows(IllegalStateException.class, () -> f.game.chooseSurpriseOpponent(f.id(), PlayerColor.RED));
        assertEquals(0, f.unlocks.get());
        f.controller.stop();
        Screen reopened = new Screen();
        var controller = new SquareEffectController(f.game, reopened, f.locks::incrementAndGet, f.unlocks::incrementAndGet);
        assertEquals("cancelled", reopened.page);
        reopened.next.run();
        assertEquals(PlayerColor.RED, f.game.turnManager().currentPlayer().color());
        assertEquals(2, f.standardCalls.get());
        assertEquals(1, f.boostCalls.get());
        assertEquals(1, f.draws.get());
        assertEquals(1, f.unlocks.get());
        controller.stop();
    }

    @Test
    void aCancelledSurpriseDoesNotCancelTheNextOne() {
        Fixture f = new Fixture(2, Map.of(6, SquareType.SURPRISE), new int[]{6, 6, 1}, 10, 20);
        f.land(0);
        f.screen.choose.accept(0);
        assertEquals("cancelled", f.screen.page);
        f.screen.next.run();
        assertTrue(f.game.opponentCancellationRoll().isEmpty());

        f.land(5); // Green plays again after the six and lands on the surprise a second time.
        assertEquals("event", f.screen.page);
        assertEquals(SurpriseEvent.RETURN_TO_CASTLE, f.screen.selected.event());
        f.screen.next.run();
        assertEquals(SquareType.CASTLE, f.game.board().squareAt(f.location(GREEN)).type());
    }

    @Test
    void surpriseQuestionSurpriseChainWaitsForFeedbackAndCapturesBeforeTheQuestion() {
        Fixture f = new Fixture(2, Map.of(6, SquareType.SURPRISE, 3, SquareType.QUESTION, 4, SquareType.SURPRISE),
                new int[]{1}, 30, 20);
        Position castle = f.location(RED);
        f.move(RED, f.at(3));
        f.land(5);
        Runnable firstContinue = f.screen.next;
        firstContinue.run();
        assertEquals("question", f.screen.page);
        assertEquals(castle, f.location(RED));
        assertEquals(f.at(3), f.location(GREEN));
        IntConsumer answer = f.screen.choose;
        answer.accept(1);
        assertEquals("feedback", f.screen.page);
        assertTrue(f.screen.correct);
        assertEquals(1, f.screen.correctNumber);
        assertEquals(f.at(3), f.location(GREEN), "Answer feedback must not move before Continue");
        answer.accept(2);
        assertTrue(f.screen.correct, "A second answer cannot replace the first");
        assertThrows(IllegalStateException.class, f.game::roll);
        assertEquals(0, f.unlocks.get());
        f.screen.next.run();
        assertEquals("event", f.screen.page);
        assertEquals(SurpriseEvent.RETURN_TO_CASTLE, f.screen.selected.event());
        assertEquals(f.at(4), f.location(GREEN));
        firstContinue.run(); // stale request cannot resolve the newer event.
        assertEquals(f.at(4), f.location(GREEN));
        f.screen.next.run();
        assertEquals(SquareType.CASTLE, f.game.board().squareAt(f.location(GREEN)).type());
        assertEquals(2, f.draws.get());
        assertEquals(1, f.unlocks.get());
    }

    @Test
    void wrongQuestionAnswerIsJudgedByGameAndMovesBackwardOnlyAfterContinue() {
        Fixture f = new Fixture(2, Map.of(6, SquareType.SURPRISE, 3, SquareType.QUESTION), new int[]{1}, 30);
        f.land(5);
        f.screen.next.run();
        f.screen.choose.accept(2);
        assertFalse(f.screen.correct);
        assertEquals(f.at(3), f.location(GREEN));
        assertEquals(1, f.screen.correctNumber);
        f.screen.next.run();
        assertEquals(f.at(2), f.location(GREEN));
        assertTrue(f.game.pendingSquareEffect().isEmpty());
        assertEquals(1, f.unlocks.get());
    }

    @Test
    void previewUsesExistingBlockingRulesAndDoesNotMoveBeforeContinue() {
        Fixture f = new Fixture(2, Map.of(6, SquareType.SURPRISE), new int[]{1}, 30);
        f.move(RED, f.at(4));
        f.move(new Piece(PlayerColor.RED, 2), f.at(4));
        f.land(5);
        assertEquals(1, f.screen.selected.backwardSteps());
        assertEquals(f.at(6), f.location(GREEN));
        f.screen.next.run();
        assertEquals(f.at(5), f.location(GREEN));
    }

    @Test
    void eventSelectionIsBoundToTheRequestAndRejectsAlternativeEventsAndOldIds() {
        Fixture f = new Fixture(2, Map.of(6, SquareType.SURPRISE), new int[]{1}, 20);
        assertThrows(IllegalStateException.class, () -> f.game.prepareSurpriseEffect(1));
        f.land(5);
        long id = f.id();
        var before = f.game.board().occupancy();
        assertThrows(IllegalArgumentException.class, () -> f.game.resolveSurpriseEffect(id, SurpriseEvent.MOVE_TO_FINISH));
        assertThrows(IllegalStateException.class, () -> f.game.beginOpponentBackward(id));
        assertThrows(IllegalStateException.class, () -> f.game.prepareSurpriseEffect(id + 1));
        assertEquals(before, f.game.board().occupancy());
        f.screen.next.run();
        assertThrows(IllegalStateException.class, () -> f.game.confirmSurpriseEffect(id));
        assertEquals(1, f.draws.get());
    }

    @Test
    void invalidDialogValuesAreIgnoredWithoutConsumingTheRealChoice() {
        Fixture f = new Fixture(2, Map.of(6, SquareType.SURPRISE), new int[]{1, 5}, 10);
        f.move(RED, f.game.routes().get(PlayerColor.RED).positions().get(7));
        f.land(5);
        f.screen.choose.accept(-1);
        f.screen.choose.accept(100);
        assertEquals(1, f.standardCalls.get());
        f.screen.choose.accept(0);
        assertEquals("pieces", f.screen.page);
        f.screen.choose.accept(9);
        assertEquals(TurnPhase.WAITING_FOR_EFFECT, f.game.turnManager().phase());
        f.screen.choose.accept(1);
        assertTrue(f.game.pendingSquareEffect().isEmpty());
    }

    @Test
    void aNotificationAlreadyResolvedByAnEarlierListenerDoesNotOpenAStaleDialog() {
        Fixture f = new Fixture(2, Map.of(6, SquareType.SURPRISE), new int[]{1});
        f.controller.stop();
        f.game.addListener(new GameListener() {
            @Override public void squareEffectRequired(PendingSquareEffect effect) {
                f.game.resolveSquareEffect(effect.id(), 0);
            }
        });
        Screen later = new Screen();
        var controller = new SquareEffectController(f.game, later, () -> { }, () -> { });
        f.land(5);
        assertTrue(f.game.pendingSquareEffect().isEmpty());
        assertEquals(0, later.shows);
        assertEquals(0, f.draws.get());
        controller.stop();
    }

    @Test
    void stoppingUnsubscribesAndInvalidatesAllSavedCallbacks() {
        Fixture f = new Fixture(2, Map.of(6, SquareType.SURPRISE, 3, SquareType.QUESTION), new int[]{1}, 30);
        f.land(5);
        Runnable old = f.screen.next;
        f.controller.stop();
        int shown = f.screen.shows;
        old.run();
        assertEquals(f.at(6), f.location(GREEN));
        f.game.resolveSquareEffect(f.id(), -3); // External orchestration cannot resurrect a stopped screen.
        assertEquals(shown, f.screen.shows);
        assertEquals(SquareType.QUESTION, f.game.pendingSquareEffect().orElseThrow().square().type());
    }

    @Test
    void directFinishAssignsRanksAndUnlocksOnlyAfterTheActualAcknowledgement() {
        Fixture f = new Fixture(2, Map.of(6, SquareType.SURPRISE), new int[]{1}, 0);
        Position finish = f.game.routes().get(PlayerColor.GREEN).finish();
        for (int i = 2; i <= 4; i++) f.move(new Piece(PlayerColor.GREEN, i), finish);
        f.land(5);
        assertFalse(f.game.isFinished());
        assertTrue(f.game.ranking().isEmpty());
        f.screen.next.run();
        assertTrue(f.game.isFinished());
        assertEquals(f.game.players(), f.game.ranking());
        assertEquals(1, f.unlocks.get());
        assertEquals(finish, f.location(GREEN));
    }

    @Test
    void cancelledOpponentEventPreservesTheOriginalSixButItsOwnSixNeverCounts() {
        Fixture f = new Fixture(2, Map.of(6, SquareType.SURPRISE), new int[]{6, 6, 6, 6}, 10);
        f.land(0);
        f.screen.choose.accept(0);
        f.screen.next.run();
        assertEquals(PlayerColor.GREEN, f.game.turnManager().currentPlayer().color());
        assertFalse(f.game.roll().cancelled());
        f.game.play(new Piece(PlayerColor.GREEN, 2));
        assertTrue(f.game.roll().cancelled());
        assertEquals(PlayerColor.RED, f.game.turnManager().currentPlayer().color());
        assertEquals(4, f.standardCalls.get());
        assertEquals(3, f.boostCalls.get());
        assertEquals(1, f.draws.get());
    }
}

package Model.game;

import Model.Difficulty;
import Model.board.Board;
import Model.board.BoardLayout;
import Model.board.CopiedLayout;
import Model.board.EasyLayout;
import Model.board.MediumLayout;
import Model.board.PlayerRouteFactory;
import Model.board.Position;
import Model.board.Square;
import Model.board.SquareColor;
import Model.board.SquareStatus;
import Model.board.SquareType;
import Model.dice.DiceRoll;
import Model.dice.Die;
import Model.dice.UltraBoostStrategy;
import Model.player.Piece;
import Model.player.Player;
import Model.player.PlayerColor;
import Model.question.QuestionDifficulty;
import Model.question.QuestionPicker;
import Model.question.StubQuestionBank;

import org.junit.jupiter.api.Test;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import static org.junit.jupiter.api.Assertions.*;

class GameTurnSurpriseTest {
    private static final Piece GREEN = new Piece(PlayerColor.GREEN, 1);
    private static final Piece GREEN2 = new Piece(PlayerColor.GREEN, 2);
    private static final Piece RED = new Piece(PlayerColor.RED, 1);
    private record Fixture(Game game, AtomicInteger standardCalls, AtomicInteger ultraCalls, AtomicLong nanos) {
        Position at(int index) { return game.routes().get(PlayerColor.GREEN).positions().get(index); }
        Position location(Piece piece) {
            return game.board().occupancy().entrySet().stream().filter(e -> e.getValue().contains(piece))
                    .map(Map.Entry::getKey).findFirst().orElseThrow();
        }
        void move(Piece piece, Position to) { game.board().movePiece(piece, location(piece), to); }
        long land(int source) {
            move(GREEN, at(source));
            game.roll();
            game.play(GREEN);
            return game.pendingSquareEffect().orElseThrow().id();
        }
        void ultra(long id) { game.resolveSurpriseEffect(id, SurpriseEvent.EXTRA_ULTRA_TURN); }
    }
    private Die sequence(AtomicInteger calls, int... faces) {
        var remaining = new ArrayDeque<Integer>();
        for (int face : faces) remaining.add(face);
        return () -> {
            calls.incrementAndGet();
            assertFalse(remaining.isEmpty(), "Unexpected extra die draw");
            return remaining.removeFirst();
        };
    }
    private Fixture fixture(Difficulty difficulty, Map<Integer, SquareType> specials,
                            int[] standardFaces, int... ultraFaces) {
        var routes = difficulty == Difficulty.MEDIUM ? PlayerRouteFactory.createMedium() : PlayerRouteFactory.createEasy();
        BoardLayout base = difficulty == Difficulty.MEDIUM ? new MediumLayout() : new EasyLayout();
        Board board = new CopiedLayout(base) {
            @Override protected void placeSpecialSquares(Square[][] s, Random random) {
                specials.forEach((index, type) -> {
                    Position p = routes.get(PlayerColor.GREEN).positions().get(index);
                    assertEquals(SquareType.NORMAL, s[p.row()][p.column()].type());
                    defineSquare(s, p.row(), p.column(), type, SquareColor.NEUTRAL, SquareStatus.ACTIVE,
                            type == SquareType.QUESTION ? QuestionDifficulty.MEDIUM : null);
                });
            }
        }.build(new Random(42));
        AtomicInteger standardCalls = new AtomicInteger(), ultraCalls = new AtomicInteger();
        AtomicLong nanos = new AtomicLong();
        Die standard = sequence(standardCalls, standardFaces);
        Die ultra = sequence(ultraCalls, ultraFaces);
        Game game = new Game(List.of(new Player("Green", PlayerColor.GREEN), new Player("Red", PlayerColor.RED)),
                difficulty, standard, () -> 2, new Random() { @Override public int nextInt(int bound) { return 0; } },
                board, routes, Clock.systemUTC(), nanos::get, new UltraBoostStrategy(standard, ultra),
                new QuestionPicker(new StubQuestionBank()));
        return new Fixture(game, standardCalls, ultraCalls, nanos);
    }
    private Fixture fixture(int[] standard, int... ultra) {
        return fixture(Difficulty.MEDIUM, Map.of(6, SquareType.SURPRISE), standard, ultra);
    }

    @Test
    void skipEffectMovesNothingAndSkipsExactlyOneFutureTurnWithoutRetriggeringTheSquare() {
        Fixture f = fixture(new int[]{1, 1, 1});
        AtomicInteger requests = new AtomicInteger();
        f.game().addListener(new GameListener() {
            @Override public void squareEffectRequired(PendingSquareEffect request) { requests.incrementAndGet(); }
        });
        long id = f.land(5);
        var before = f.game().board().occupancy();
        assertTrue(f.game().resolveSurpriseEffect(id, SurpriseEvent.SKIP_NEXT_TURN).isEmpty());
        assertEquals(before, f.game().board().occupancy());
        assertTrue(f.game().pendingSquareEffect().isEmpty());
        assertEquals(PlayerColor.RED, f.game().turnManager().currentPlayer().color());
        f.game().roll(); // Red cannot leave Castle on 1; Green's next opportunity is skipped.
        assertEquals(PlayerColor.RED, f.game().turnManager().currentPlayer().color());
        f.game().roll();
        assertEquals(PlayerColor.GREEN, f.game().turnManager().currentPlayer().color());
        assertEquals(1, requests.get());
        assertEquals(0, f.ultraCalls().get());
    }

    @Test
    void skipAfterSixCancelsThatBonusAndDoesNotAlsoPenalizeTheFollowingRound() {
        Fixture f = fixture(new int[]{6, 1});
        long id = f.land(0);
        f.game().resolveSurpriseEffect(id, SurpriseEvent.SKIP_NEXT_TURN);
        assertEquals(PlayerColor.RED, f.game().turnManager().currentPlayer().color());
        f.game().roll();
        assertEquals(PlayerColor.GREEN, f.game().turnManager().currentPlayer().color());
    }

    @Test
    void ultraIsDeferredUntilEffectResolutionAllowsAnyLegalPieceAndRestoresOrdinaryMediumTurns() {
        Fixture f = fixture(new int[]{1, 3, 2}, 3);
        f.move(GREEN2, f.at(20));
        long id = f.land(5);
        assertFalse(f.game().turnManager().isUltraBoostTurn());
        assertThrows(IllegalStateException.class, f.game()::roll);
        f.ultra(id);
        assertTrue(f.game().turnManager().isUltraBoostTurn());
        assertEquals(TurnPhase.WAITING_FOR_ROLL, f.game().turnManager().phase());
        assertEquals(1, f.standardCalls().get());
        assertEquals(0, f.ultraCalls().get());
        List<TurnRoll> notifications = new ArrayList<>();
        f.game().addListener(new GameListener() {
            @Override public void rolled(Player player, TurnRoll roll) { notifications.add(roll); }
        });
        TurnRoll roll = f.game().roll();
        assertTrue(roll.ultraBoost());
        assertEquals(new DiceRoll(3, 3, 6), roll.dice());
        assertEquals(List.of(roll), notifications);
        MoveCandidate choice = f.game().legalMoves().stream().filter(m -> m.piece().equals(GREEN2)).findFirst().orElseThrow();
        assertEquals(f.at(26), choice.destination());
        f.game().play(GREEN2);
        assertEquals(f.at(6), f.location(GREEN), "The landing piece need not be selected");
        assertEquals(PlayerColor.RED, f.game().turnManager().currentPlayer().color());
        assertFalse(f.game().turnManager().isUltraBoostTurn());
        assertEquals(new TurnRoll(new DiceRoll(2, 2, 2), false), f.game().roll());
        assertEquals(1, f.ultraCalls().get());
        assertEquals(Difficulty.MEDIUM, f.game().difficulty());
    }

    @Test
    void standardSixCanReleaseACastlePieceEvenWhenUltraMultiplierIsZero() {
        Fixture f = fixture(new int[]{1, 6, 2}, 1);
        long id = f.land(5);
        f.ultra(id);
        TurnRoll roll = f.game().roll();
        assertEquals(0, roll.dice().distance());
        assertEquals(List.of(2, 3, 4), f.game().legalMoves().stream().map(m -> m.piece().number()).toList());
        f.game().play(GREEN2);
        assertEquals(f.at(0), f.location(GREEN2));
        assertEquals(f.at(6), f.location(GREEN));
        assertFalse(f.game().turnManager().isUltraBoostTurn());
        assertEquals(PlayerColor.GREEN, f.game().turnManager().currentPlayer().color(), "Special six earns an ordinary turn");
        assertEquals(new TurnRoll(new DiceRoll(2, 2, 2), false), f.game().roll());
        assertEquals(1, f.ultraCalls().get());
    }

    @Test
    void homePathUsesStandardOnlyEvenWithZeroOrLargeUltraMultiplier() {
        for (int special : new int[]{1, 6}) {
            Fixture f = fixture(new int[]{1, 3}, special);
            f.move(GREEN2, f.at(112));
            long id = f.land(5);
            f.ultra(id);
            f.game().roll();
            MoveCandidate homeMove = f.game().legalMoves().stream()
                    .filter(m -> m.piece().equals(GREEN2)).findFirst().orElseThrow();
            assertEquals(3, homeMove.path().size());
            assertEquals(f.game().routes().get(PlayerColor.GREEN).finish(), homeMove.destination());
            f.game().play(GREEN2);
            assertEquals(homeMove.destination(), f.location(GREEN2));
        }
    }

    @Test
    void zeroSharedDistanceWithNoCastleExitOrHomeMoveEndsTheSpecialTurnWithoutReactivation() {
        Fixture f = fixture(new int[]{1, 2}, 1);
        AtomicInteger effects = new AtomicInteger();
        f.game().addListener(new GameListener() {
            @Override public void squareEffectRequired(PendingSquareEffect effect) { effects.incrementAndGet(); }
        });
        long id = f.land(5);
        f.ultra(id);
        var before = f.game().board().occupancy();
        TurnRoll roll = f.game().roll();
        assertTrue(roll.ultraBoost());
        assertEquals(0, roll.dice().distance());
        assertTrue(f.game().legalMoves().isEmpty());
        assertEquals(before, f.game().board().occupancy());
        assertEquals(1, effects.get());
        assertTrue(f.game().pendingSquareEffect().isEmpty());
        assertEquals(PlayerColor.RED, f.game().turnManager().currentPlayer().color());
        assertFalse(f.game().turnManager().isUltraBoostTurn());
    }

    @Test
    void ultraMovementKeepsCaptureAndFullMovePreferenceRules() {
        for (boolean block : new boolean[]{false, true}) {
            Fixture f = fixture(new int[]{1, 3}, 3);
            f.move(GREEN2, f.at(20));
            Position redCastle = f.location(RED);
            f.move(RED, f.at(block ? 23 : 26));
            if (block) f.move(new Piece(PlayerColor.RED, 2), f.at(23));
            long id = f.land(5);
            f.ultra(id);
            f.game().roll();
            if (block) {
                assertFalse(f.game().legalMoves().stream().anyMatch(m -> m.piece().equals(GREEN2)),
                        "The landing piece has a full move, so the blocked piece cannot take a partial move");
                assertEquals(f.at(20), f.location(GREEN2));
            } else {
                f.game().play(GREEN2);
                assertEquals(f.at(26), f.location(GREEN2));
                assertEquals(redCastle, f.location(RED));
            }
        }
    }

    @Test
    void specialLandingPausesBeforeTurnTransitionAndCanGrantAnotherTemporaryUltraTurn() {
        Fixture f = fixture(Difficulty.MEDIUM, Map.of(6, SquareType.SURPRISE, 12, SquareType.SURPRISE),
                new int[]{1, 3, 1}, 3, 2);
        long first = f.land(5);
        f.ultra(first);
        f.game().roll();
        f.game().play(GREEN);
        var second = f.game().pendingSquareEffect().orElseThrow();
        assertEquals(f.at(12), second.square().position());
        assertTrue(second.id() > first);
        assertEquals(TurnPhase.WAITING_FOR_EFFECT, f.game().turnManager().phase());
        assertTrue(f.game().turnManager().isUltraBoostTurn());
        assertThrows(IllegalStateException.class, f.game()::roll);
        f.ultra(second.id());
        assertTrue(f.game().roll().ultraBoost());
        f.game().play(GREEN);
        assertEquals(PlayerColor.RED, f.game().turnManager().currentPlayer().color());
        assertFalse(f.game().turnManager().isUltraBoostTurn());
        assertEquals(2, f.ultraCalls().get());
    }

    @Test
    void winningDuringUltraFreezesDurationAndDiscardsQueuedOrdinarySixBonus() {
        Fixture f = fixture(Difficulty.MEDIUM, Map.of(107, SquareType.SURPRISE), new int[]{6, 4}, 3);
        Player green = f.game().players().getFirst();
        Position finish = f.game().routes().get(PlayerColor.GREEN).finish();
        for (Piece piece : green.pieces().subList(1, 4)) f.move(piece, finish);
        long id = f.land(101);
        f.ultra(id);
        f.game().roll();
        assertEquals(finish, f.game().legalMoves().getFirst().destination());
        f.nanos().set(500);
        f.game().play(GREEN);
        assertTrue(f.game().isFinished());
        assertEquals(f.game().players(), f.game().ranking());
        assertFalse(f.game().turnManager().isUltraBoostTurn());
        assertEquals(Duration.ofNanos(500), f.game().duration());
        f.nanos().set(900);
        assertEquals(Duration.ofNanos(500), f.game().duration());
        assertThrows(IllegalStateException.class, f.game()::roll);
        assertEquals(1, f.ultraCalls().get());
    }

    @Test
    void pendingMoveRefreshUsesTheSameFullUltraRollWithoutRollingAgain() {
        Fixture f = fixture(new int[]{1, 3}, 3);
        f.move(GREEN2, f.at(20));
        long id = f.land(5);
        f.ultra(id);
        f.game().roll();
        f.game().moveBackward(GREEN2, 1);
        MoveCandidate refreshed = f.game().legalMoves().stream()
                .filter(m -> m.piece().equals(GREEN2)).findFirst().orElseThrow();
        assertEquals(f.at(19), refreshed.source());
        assertEquals(f.at(25), refreshed.destination());
        assertEquals(6, refreshed.path().size());
        assertEquals(2, f.standardCalls().get());
        assertEquals(1, f.ultraCalls().get());
    }

    @Test
    void anUnplayableUltraSixStillGrantsAnOrdinaryTurn() {
        Fixture f = fixture(new int[]{1, 6, 2}, 1);
        f.move(RED, f.at(0));
        f.move(new Piece(PlayerColor.RED, 2), f.at(0));
        long id = f.land(5);
        f.ultra(id);
        var roll = f.game().roll();
        assertTrue(roll.ultraBoost());
        assertTrue(f.game().legalMoves().isEmpty());
        assertEquals(PlayerColor.GREEN, f.game().turnManager().currentPlayer().color());
        assertFalse(f.game().turnManager().isUltraBoostTurn());
        assertEquals(new TurnRoll(new DiceRoll(2, 2, 2), false), f.game().roll());
        assertEquals(1, f.ultraCalls().get());
    }

    @Test
    void skipFromAnUltraLandingCancelsItsSixBonusOnlyOnce() {
        Fixture f = fixture(Difficulty.MEDIUM, Map.of(6, SquareType.SURPRISE, 12, SquareType.SURPRISE),
                new int[]{1, 6, 1}, 2);
        long first = f.land(5);
        f.ultra(first);
        f.game().roll();
        f.game().play(GREEN);
        long second = f.game().pendingSquareEffect().orElseThrow().id();
        f.game().resolveSurpriseEffect(second, SurpriseEvent.SKIP_NEXT_TURN);
        assertEquals(PlayerColor.RED, f.game().turnManager().currentPlayer().color());
        f.game().roll();
        assertEquals(PlayerColor.GREEN, f.game().turnManager().currentPlayer().color());
        assertFalse(f.game().turnManager().isUltraBoostTurn());
    }

    @Test
    void rejectsStaleRepliesQuestionEffectsAndChoicesDuringOpponentSelectionWithoutSchedulingATurn() {
        for (SurpriseEvent event : List.of(SurpriseEvent.SKIP_NEXT_TURN, SurpriseEvent.EXTRA_ULTRA_TURN)) {
            Fixture f = fixture(new int[]{1});
            long id = f.land(5);
            assertThrows(IllegalStateException.class, () -> f.game().resolveSurpriseEffect(id + 1, event));
            f.move(GREEN, f.at(7));
            assertThrows(IllegalStateException.class, () -> f.game().resolveSurpriseEffect(id, event));
            f.move(GREEN, f.at(6));
            f.game().resolveSquareEffect(id, 0);
            assertEquals(PlayerColor.RED, f.game().turnManager().currentPlayer().color());
            assertFalse(f.game().turnManager().isUltraBoostTurn());
            assertThrows(IllegalStateException.class, () -> f.game().resolveSurpriseEffect(id, event));

            Fixture q = fixture(Difficulty.MEDIUM, Map.of(6, SquareType.QUESTION), new int[]{1});
            long question = q.land(5);
            assertThrows(IllegalArgumentException.class, () -> q.game().resolveSurpriseEffect(question, event));
            assertTrue(q.game().pendingSquareEffect().isPresent());

            Fixture opponent = fixture(new int[]{1});
            long choice = opponent.land(5);
            opponent.game().beginOpponentBackward(choice);
            assertThrows(IllegalStateException.class, () -> opponent.game().resolveSurpriseEffect(choice, event));
            assertTrue(opponent.game().pendingOpponentMove().isPresent());
            assertEquals(0, opponent.ultraCalls().get());
        }
    }
}

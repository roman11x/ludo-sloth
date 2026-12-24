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
import Model.player.Piece;
import Model.player.Player;
import Model.player.PlayerColor;
import Model.question.QuestionDifficulty;

import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class GameDiceStrategyTest {
    private static final List<PlayerColor> COLORS = List.of(
            PlayerColor.GREEN, PlayerColor.YELLOW, PlayerColor.BLUE, PlayerColor.RED);
    private static final Piece GREEN = new Piece(PlayerColor.GREEN, 1);
    private static final Piece GREEN2 = new Piece(PlayerColor.GREEN, 2);
    private static final Piece RED = new Piece(PlayerColor.RED, 1);

    private record Fixture(Game game, AtomicInteger standardCalls, AtomicInteger boostCalls, AtomicInteger ultraCalls) {
        Position at(int index) { return game.routes().get(PlayerColor.GREEN).positions().get(index); }
        Position location(Piece piece) {
            return game.board().occupancy().entrySet().stream().filter(e -> e.getValue().contains(piece))
                    .map(Map.Entry::getKey).findFirst().orElseThrow();
        }
        void move(Piece piece, Position to) { game.board().movePiece(piece, location(piece), to); }
        long effectId() { return game.pendingSquareEffect().orElseThrow().id(); }
    }

    private Random first() {
        return new Random() { @Override public int nextInt(int bound) { return 0; } };
    }
    private List<Player> players(int count) {
        return COLORS.subList(0, count).stream().map(c -> new Player(c.name(), c)).toList();
    }
    private Die sequence(AtomicInteger calls, int... faces) {
        var values = new ArrayDeque<Integer>();
        for (int face : faces) values.add(face);
        return () -> {
            calls.incrementAndGet();
            assertFalse(values.isEmpty(), "Unexpected die draw");
            return values.removeFirst();
        };
    }

    /** Inject layout/routes while public Medium initialization remains a separate integration task. */
    private Fixture fixture(Difficulty difficulty, int count, Map<Integer, SquareType> specials,
                            int[] standardFaces, int[] boostFaces, int... ultraFaces) {
        var routes = difficulty == Difficulty.MEDIUM ? PlayerRouteFactory.createMedium() : PlayerRouteFactory.createEasy();
        BoardLayout base = difficulty == Difficulty.MEDIUM ? new MediumLayout() : new EasyLayout();
        Board board = new CopiedLayout(base) {
            @Override protected void placeSpecialSquares(Square[][] s, Random random) {
                specials.forEach((index, type) -> {
                    Position p = routes.get(PlayerColor.GREEN).positions().get(index);
                    defineSquare(s, p.row(), p.column(), type, SquareColor.NEUTRAL, SquareStatus.ACTIVE,
                            type == SquareType.QUESTION ? QuestionDifficulty.EASY : null);
                });
            }
        }.build(new Random(42));
        AtomicInteger standardCalls = new AtomicInteger(), boostCalls = new AtomicInteger(), ultraCalls = new AtomicInteger();
        Die standard = sequence(standardCalls, standardFaces), boost = sequence(boostCalls, boostFaces);
        Game game = new GameBuilder(players(count)).difficulty(difficulty).standardDie(standard).boostDie(boost)
                .ultraBoostDie(sequence(ultraCalls, ultraFaces)).firstPlayerRandom(first()).board(board, routes)
                .nanoTime(() -> 0L).build();
        return new Fixture(game, standardCalls, boostCalls, ultraCalls);
    }

    @Test
    void selectsEasyOrMediumFromDifficultyAndUsesItsDistanceForTwoToFourPlayers() {
        for (Difficulty difficulty : List.of(Difficulty.EASY, Difficulty.MEDIUM)) {
            for (int count = 2; count <= 4; count++) {
                Fixture f = fixture(difficulty, count, Map.of(), new int[]{4}, new int[]{3});
                f.move(GREEN, f.at(0));
                TurnRoll result = f.game().roll();
                int distance = difficulty == Difficulty.MEDIUM ? 8 : 4;
                assertEquals(new DiceRoll(4, difficulty == Difficulty.MEDIUM ? 3 : 0, distance), result.dice());
                assertFalse(result.ultraBoost());
                MoveCandidate choice = f.game().legalMoves().getFirst();
                assertEquals(distance, choice.path().size());
                assertEquals(f.at(distance), choice.destination());
                f.game().play(GREEN);
                assertEquals(f.at(distance), f.location(GREEN));
                assertEquals(PlayerColor.YELLOW, f.game().turnManager().currentPlayer().color());
                assertEquals(1, f.standardCalls().get());
                assertEquals(difficulty == Difficulty.MEDIUM ? 1 : 0, f.boostCalls().get());
                assertEquals(0, f.ultraCalls().get());
            }
        }
    }

    @Test
    void legacyPublicEasyConstructorStillUsesOnlyTheControlledStandardDie() {
        AtomicInteger calls = new AtomicInteger();
        Game game = new GameBuilder(players(2)).standardDie(sequence(calls, 6)).boardRandom(new Random(42))
                .firstPlayerRandom(first()).build();
        assertEquals(new TurnRoll(6, false), game.roll());
        assertEquals(4, game.legalMoves().size());
        assertEquals(Difficulty.EASY, game.difficulty());
        assertEquals(1, calls.get());
    }

    @Test
    void normalMediumZeroDoesNotReactivateASpecialSquareButStillPermitsCastleExitOnSix() {
        for (int standard : new int[]{2, 6}) {
            Fixture f = fixture(Difficulty.MEDIUM, 2, Map.of(6, SquareType.SURPRISE),
                    new int[]{standard}, new int[]{1});
            f.move(GREEN, f.at(6));
            AtomicInteger effects = new AtomicInteger();
            f.game().addListener(new GameListener() {
                @Override public void squareEffectRequired(PendingSquareEffect effect) { effects.incrementAndGet(); }
            });
            var before = f.game().board().occupancy();
            TurnRoll result = f.game().roll();
            assertEquals(new DiceRoll(standard, 1, 0), result.dice());
            assertFalse(result.ultraBoost());
            if (standard == 6) {
                assertEquals(List.of(2, 3, 4), f.game().legalMoves().stream().map(m -> m.piece().number()).toList());
                f.game().play(GREEN2);
                assertEquals(f.at(0), f.location(GREEN2));
                assertEquals(PlayerColor.GREEN, f.game().turnManager().currentPlayer().color());
            } else {
                assertTrue(f.game().legalMoves().isEmpty());
                assertEquals(before, f.game().board().occupancy());
                assertEquals(PlayerColor.YELLOW, f.game().turnManager().currentPlayer().color());
            }
            assertEquals(0, effects.get());
            assertTrue(f.game().pendingSquareEffect().isEmpty());
            assertEquals(f.at(6), f.location(GREEN));
        }
    }

    @Test
    void normalMediumHomePathUsesStandardEvenWhenSharedDistanceIsZeroOrDoubled() {
        for (int boost : new int[]{1, 3}) {
            Fixture f = fixture(Difficulty.MEDIUM, 2, Map.of(), new int[]{3}, new int[]{boost});
            f.move(GREEN, f.at(112));
            TurnRoll result = f.game().roll();
            assertEquals(3 * (boost - 1), result.dice().distance());
            MoveCandidate move = f.game().legalMoves().getFirst();
            assertEquals(3, move.path().size());
            assertEquals(f.game().routes().get(PlayerColor.GREEN).finish(), move.destination());
            f.game().play(GREEN);
            assertEquals(move.destination(), f.location(GREEN));
        }
    }

    @Test
    void thirdNormalMediumSixPreservesBothDiceCancelsMovementAndAdvances() {
        Fixture f = fixture(Difficulty.MEDIUM, 2, Map.of(), new int[]{6, 6, 6}, new int[]{1, 2, 3});
        List<TurnRoll> events = new ArrayList<>();
        f.game().addListener(new GameListener() {
            @Override public void rolled(Player p, TurnRoll roll) { events.add(roll); }
        });
        f.game().roll();
        f.game().play(GREEN); // Leave Castle on Standard six, despite shared distance zero.
        f.game().roll();
        f.game().play(GREEN); // Move six squares on the second roll.
        var before = f.game().board().occupancy();
        TurnRoll cancelled = f.game().roll();
        assertTrue(cancelled.cancelled());
        assertEquals(new DiceRoll(6, 3, 12), cancelled.dice());
        assertEquals(before, f.game().board().occupancy());
        assertTrue(f.game().legalMoves().isEmpty());
        assertEquals(PlayerColor.YELLOW, f.game().turnManager().currentPlayer().color());
        assertEquals(cancelled, events.getLast());
        assertEquals(3, f.standardCalls().get());
        assertEquals(3, f.boostCalls().get());
        assertEquals(0, f.ultraCalls().get());
    }

    @Test
    void temporaryUltraUsesItsOwnDieAndThenReturnsToMediumBoost() {
        Fixture f = fixture(Difficulty.MEDIUM, 2, Map.of(6, SquareType.SURPRISE),
                new int[]{1, 6, 2}, new int[]{2, 3}, 1);
        f.move(GREEN, f.at(5));
        assertEquals(new DiceRoll(1, 2, 1), f.game().roll().dice());
        f.game().play(GREEN);
        f.game().resolveSurpriseEffect(f.effectId(), SurpriseEvent.EXTRA_ULTRA_TURN);
        assertEquals(1, f.boostCalls().get());
        assertEquals(0, f.ultraCalls().get());
        TurnRoll special = f.game().roll();
        assertTrue(special.ultraBoost());
        assertEquals(new DiceRoll(6, 1, 0), special.dice());
        f.game().play(GREEN2); // Any legal piece can leave Castle on the special Standard six.
        assertFalse(f.game().turnManager().isUltraBoostTurn());
        TurnRoll normal = f.game().roll();
        assertFalse(normal.ultraBoost());
        assertEquals(new DiceRoll(2, 3, 4), normal.dice());
        assertEquals(4, f.game().legalMoves().stream().filter(m -> m.piece().equals(GREEN2)).findFirst().orElseThrow().path().size());
        f.game().play(GREEN2);
        assertEquals(f.at(4), f.location(GREEN2));
        assertEquals(Difficulty.MEDIUM, f.game().difficulty());
        assertEquals(3, f.standardCalls().get());
        assertEquals(2, f.boostCalls().get());
        assertEquals(1, f.ultraCalls().get());
    }

    @Test
    void originalMediumSixBonusSurvivesTheTemporaryUltraTurnAndUsesMediumDiceAfterward() {
        Fixture f = fixture(Difficulty.MEDIUM, 2, Map.of(6, SquareType.SURPRISE),
                new int[]{6, 3, 2}, new int[]{2, 3}, 6);
        f.move(GREEN, f.at(0));
        f.game().roll();
        f.game().play(GREEN);
        f.game().resolveSurpriseEffect(f.effectId(), SurpriseEvent.EXTRA_ULTRA_TURN);
        assertEquals(new DiceRoll(3, 6, 15), f.game().roll().dice());
        f.game().play(GREEN);
        assertEquals(PlayerColor.GREEN, f.game().turnManager().currentPlayer().color());
        assertEquals(new DiceRoll(2, 3, 4), f.game().roll().dice());
        f.game().play(GREEN);
        assertEquals(PlayerColor.YELLOW, f.game().turnManager().currentPlayer().color());
        assertEquals(2, f.boostCalls().get());
        assertEquals(1, f.ultraCalls().get());
    }

    @Test
    void refreshesOrdinaryMediumChoicesFromTheSameRollWithoutDrawingAgain() {
        Fixture f = fixture(Difficulty.MEDIUM, 2, Map.of(), new int[]{3}, new int[]{3});
        f.move(GREEN, f.at(20));
        f.game().roll();
        f.game().moveBackward(GREEN, 1);
        MoveCandidate refreshed = f.game().legalMoves().getFirst();
        assertEquals(f.at(19), refreshed.source());
        assertEquals(f.at(25), refreshed.destination());
        assertEquals(6, refreshed.path().size());
        assertEquals(1, f.standardCalls().get());
        assertEquals(1, f.boostCalls().get());
        assertEquals(0, f.ultraCalls().get());
    }

    @Test
    void opponentSurpriseRollDrawsStandardOnlyAndDoesNotChangeOrdinaryBoost() {
        Fixture f = fixture(Difficulty.MEDIUM, 4, Map.of(6, SquareType.SURPRISE),
                new int[]{1, 6}, new int[]{2});
        var redRoute = f.game().routes().get(PlayerColor.RED);
        f.move(RED, redRoute.positions().get(7));
        f.move(GREEN, f.at(5));
        f.game().roll();
        f.game().play(GREEN);
        long id = f.effectId();
        f.game().beginOpponentBackward(id);
        var choice = f.game().chooseOpponent(id, PlayerColor.RED).orElseThrow();
        assertEquals(6, choice.roll());
        assertEquals(3, choice.steps());
        f.game().playOpponentPiece(id, RED);
        assertEquals(redRoute.positions().get(4), f.location(RED));
        assertEquals(PlayerColor.YELLOW, f.game().turnManager().currentPlayer().color());
        assertEquals(2, f.standardCalls().get());
        assertEquals(1, f.boostCalls().get());
        assertEquals(0, f.ultraCalls().get());
    }

    @Test
    void invalidMediumBoostLeavesTheBoardAndTurnUnchanged() {
        Fixture f = fixture(Difficulty.MEDIUM, 2, Map.of(), new int[]{6}, new int[]{4});
        var before = f.game().board().occupancy();
        assertThrows(IllegalArgumentException.class, f.game()::roll);
        assertEquals(before, f.game().board().occupancy());
        assertTrue(f.game().legalMoves().isEmpty());
        assertEquals(PlayerColor.GREEN, f.game().turnManager().currentPlayer().color());
        assertEquals(TurnPhase.WAITING_FOR_ROLL, f.game().turnManager().phase());
        assertEquals(0, f.ultraCalls().get());
    }
}

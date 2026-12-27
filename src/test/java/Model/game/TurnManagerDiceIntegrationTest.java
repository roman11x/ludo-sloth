package Model.game;

import Model.dice.DiceRoll;
import Model.dice.DiceStrategy;
import Model.dice.Die;
import Model.dice.EasyStrategy;
import Model.dice.MediumStrategy;
import Model.dice.UltraBoostStrategy;
import Model.player.Player;
import Model.player.PlayerColor;

import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class TurnManagerDiceIntegrationTest {
    private static final List<PlayerColor> COLORS = List.of(
            PlayerColor.GREEN, PlayerColor.YELLOW, PlayerColor.BLUE, PlayerColor.RED);

    private List<Player> players(int count) {
        return COLORS.subList(0, count).stream().map(c -> new Player(c.name(), c)).toList();
    }
    private Random first() {
        return new Random() { @Override public int nextInt(int bound) { return 0; } };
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
    private void scheduleUltra(TurnManager turns) {
        turns.pauseForEffect();
        turns.grantUltraBoostTurn(PlayerColor.GREEN);
        turns.resumeAfterEffect();
        turns.completeTurn(PlayerColor.GREEN);
    }

    @Test
    void normalMediumUsesBothDiceAndStandardBasedTurnsForEveryFaceAndTwoToFourPlayers() {
        for (int count = 2; count <= 4; count++) {
            for (int standard = 1; standard <= 6; standard++) {
                for (int boost = 1; boost <= 3; boost++) {
                    AtomicInteger standardCalls = new AtomicInteger(), boostCalls = new AtomicInteger();
                    var strategy = new MediumStrategy(sequence(standardCalls, standard), sequence(boostCalls, boost));
                    TurnManager turns = new TurnManager(players(count), strategy, first());
                    TurnRoll result = turns.roll(PlayerColor.GREEN);
                    assertEquals(new DiceRoll(standard, boost, standard * (boost - 1)), result.dice());
                    assertEquals(standard, result.value(), "value is Standard, never the multiplied distance");
                    assertFalse(result.ultraBoost());
                    assertFalse(result.cancelled());
                    assertEquals(TurnPhase.WAITING_FOR_MOVE, turns.phase());
                    assertThrows(IllegalStateException.class, () -> turns.roll(PlayerColor.GREEN));
                    assertEquals(1, standardCalls.get());
                    assertEquals(1, boostCalls.get());
                    turns.completeTurn(PlayerColor.GREEN);
                    assertEquals(standard == 6 ? PlayerColor.GREEN : PlayerColor.YELLOW, turns.currentPlayer().color());
                }
            }
        }
    }

    @Test
    void thirdNormalSixReturnsItsOriginalBoostAndDistanceWhileCancellingTheTurn() {
        AtomicInteger standardCalls = new AtomicInteger(), boostCalls = new AtomicInteger();
        var strategy = new MediumStrategy(sequence(standardCalls, 6, 6, 6), sequence(boostCalls, 1, 2, 3));
        TurnManager turns = new TurnManager(players(2), strategy, first());
        TurnRoll first = turns.roll(PlayerColor.GREEN);
        assertEquals(0, first.dice().distance());
        turns.completeTurn(PlayerColor.GREEN); // A zero-distance six still gives another turn.
        TurnRoll second = turns.roll(PlayerColor.GREEN);
        assertEquals(6, second.dice().distance());
        turns.completeTurn(PlayerColor.GREEN);
        TurnRoll third = turns.roll(PlayerColor.GREEN);
        assertTrue(third.cancelled());
        assertFalse(third.ultraBoost());
        assertEquals(new DiceRoll(6, 3, 12), third.dice());
        assertEquals(PlayerColor.YELLOW, turns.currentPlayer().color());
        assertEquals(TurnPhase.WAITING_FOR_ROLL, turns.phase());
        assertThrows(IllegalStateException.class,
                () -> turns.requireCanMove(PlayerColor.GREEN, players(2).getFirst().pieces().getFirst()));
        assertEquals(new DiceRoll(6, 1, 0), first.dice(), "Earlier snapshots remain unchanged");
        assertEquals(3, standardCalls.get());
        assertEquals(3, boostCalls.get());
    }

    @Test
    void switchesMediumToUltraAndBackWithoutResettingOrIncrementingTheNormalSixCounter() {
        for (int priorSixes : new int[]{1, 2}) {
            for (int specialStandard : new int[]{3, 6}) {
                int[] standardFaces = priorSixes == 1 ? new int[]{6, specialStandard, 6, 6}
                        : new int[]{6, 6, specialStandard, 6};
                AtomicInteger standardCalls = new AtomicInteger(), boostCalls = new AtomicInteger(), ultraCalls = new AtomicInteger();
                Die standard = sequence(standardCalls, standardFaces);
                Die boost = () -> { boostCalls.incrementAndGet(); return 2; };
                Die ultra = sequence(ultraCalls, 6);
                TurnManager turns = new TurnManager(players(2), new MediumStrategy(standard, boost), first(),
                        new UltraBoostStrategy(standard, ultra));
                for (int i = 0; i < priorSixes; i++) {
                    assertFalse(turns.roll(PlayerColor.GREEN).cancelled());
                    if (i < priorSixes - 1) turns.completeTurn(PlayerColor.GREEN);
                }
                scheduleUltra(turns);
                TurnRoll special = turns.roll(PlayerColor.GREEN);
                assertTrue(special.ultraBoost());
                assertFalse(special.cancelled(), "A special six after two normal sixes remains valid");
                assertEquals(new DiceRoll(specialStandard, 6, specialStandard * 5), special.dice());
                turns.completeTurn(PlayerColor.GREEN);
                assertFalse(turns.isUltraBoostTurn());
                for (int i = priorSixes; i < 3; i++) {
                    TurnRoll normal = turns.roll(PlayerColor.GREEN);
                    assertFalse(normal.ultraBoost());
                    assertEquals(new DiceRoll(6, 2, 6), normal.dice());
                    assertEquals(i == 2, normal.cancelled());
                    if (!normal.cancelled()) turns.completeTurn(PlayerColor.GREEN);
                }
                assertEquals(PlayerColor.YELLOW, turns.currentPlayer().color());
                assertEquals(4, standardCalls.get());
                assertEquals(3, boostCalls.get(), "Boost is rolled only on the three ordinary turns");
                assertEquals(1, ultraCalls.get());
            }
        }
    }

    @Test
    void skipAfterZeroDistanceMediumSixCancelsOneBonusAndLeavesTheFollowingRoundPlayable() {
        var strategy = new MediumStrategy(sequence(new AtomicInteger(), 6, 1), sequence(new AtomicInteger(), 1, 3));
        TurnManager turns = new TurnManager(players(2), strategy, first(), () -> fail("No Ultra roll expected"));
        assertEquals(0, turns.roll(PlayerColor.GREEN).dice().distance());
        turns.pauseForEffect();
        turns.skipNextTurn(PlayerColor.GREEN);
        turns.resumeAfterEffect();
        turns.completeTurn(PlayerColor.GREEN);
        assertEquals(PlayerColor.YELLOW, turns.currentPlayer().color());
        assertEquals(new DiceRoll(1, 3, 2), turns.roll(PlayerColor.YELLOW).dice());
        turns.completeTurn(PlayerColor.YELLOW);
        assertEquals(PlayerColor.GREEN, turns.currentPlayer().color());
    }

    @Test
    void pauseAndResumeKeepTheSixAndDoNotCallEitherStrategyAgain() {
        AtomicInteger normalCalls = new AtomicInteger(), specialCalls = new AtomicInteger();
        DiceRoll expected = new DiceRoll(6, 3, 12);
        TurnManager turns = new TurnManager(players(2), () -> { normalCalls.incrementAndGet(); return expected; },
                first(), () -> { specialCalls.incrementAndGet(); return new DiceRoll(1, 2, 1); });
        assertSame(expected, turns.roll(PlayerColor.GREEN).dice());
        turns.pauseForEffect();
        assertThrows(IllegalStateException.class, () -> turns.roll(PlayerColor.GREEN));
        assertThrows(IllegalStateException.class, () -> turns.roll(PlayerColor.YELLOW));
        turns.resumeAfterEffect();
        assertEquals(TurnPhase.WAITING_FOR_MOVE, turns.phase());
        turns.completeTurn(PlayerColor.GREEN);
        assertEquals(PlayerColor.GREEN, turns.currentPlayer().color(), "The six from before the pause still earns a turn");
        assertEquals(TurnPhase.WAITING_FOR_ROLL, turns.phase());
        assertEquals(1, normalCalls.get());
        assertEquals(0, specialCalls.get());
    }

    @Test
    void rejectedMediumRollDoesNotResetTheExistingSixCounterOrAdvanceTheTurn() {
        var strategy = new MediumStrategy(sequence(new AtomicInteger(), 6, 1, 6, 6),
                sequence(new AtomicInteger(), 2, 4, 1, 2));
        TurnManager turns = new TurnManager(players(2), strategy, first());
        turns.roll(PlayerColor.GREEN);
        turns.completeTurn(PlayerColor.GREEN);
        assertThrows(IllegalArgumentException.class, () -> turns.roll(PlayerColor.GREEN));
        assertEquals(PlayerColor.GREEN, turns.currentPlayer().color());
        assertEquals(TurnPhase.WAITING_FOR_ROLL, turns.phase());
        assertFalse(turns.roll(PlayerColor.GREEN).cancelled());
        turns.completeTurn(PlayerColor.GREEN);
        assertTrue(turns.roll(PlayerColor.GREEN).cancelled());
    }

    @Test
    void invalidSpecialResultKeepsUltraPendingAndDoesNotAffectTheTwoPriorNormalSixes() {
        AtomicInteger specialCalls = new AtomicInteger();
        var ordinary = new MediumStrategy(() -> 6, () -> 2);
        TurnManager turns = new TurnManager(players(2), ordinary, first(), () -> specialCalls.getAndIncrement() == 0
                ? new DiceRoll(6, 0, 6) : new DiceRoll(3, 2, 3));
        turns.roll(PlayerColor.GREEN);
        turns.completeTurn(PlayerColor.GREEN);
        turns.roll(PlayerColor.GREEN);
        scheduleUltra(turns);
        assertThrows(IllegalArgumentException.class, () -> turns.roll(PlayerColor.GREEN));
        assertEquals(TurnPhase.WAITING_FOR_ROLL, turns.phase());
        assertTrue(turns.isUltraBoostTurn());
        assertEquals(PlayerColor.GREEN, turns.currentPlayer().color());
        assertTrue(turns.roll(PlayerColor.GREEN).ultraBoost());
        turns.completeTurn(PlayerColor.GREEN);
        assertTrue(turns.roll(PlayerColor.GREEN).cancelled());
    }

    @Test
    void rejectsMissingStrategiesOrNullResultsBeforeChangingPhase() {
        assertThrows(NullPointerException.class,
                () -> new TurnManager(players(2), (DiceStrategy) null, first()));
        assertThrows(NullPointerException.class,
                () -> new TurnManager(players(2), new EasyStrategy(), first(), null));
        TurnManager turns = new TurnManager(players(2), (DiceStrategy) () -> null, first());
        assertThrows(IllegalStateException.class, () -> turns.roll(PlayerColor.YELLOW));
        assertThrows(NullPointerException.class, () -> turns.roll(PlayerColor.GREEN));
        assertEquals(PlayerColor.GREEN, turns.currentPlayer().color());
        assertEquals(TurnPhase.WAITING_FOR_ROLL, turns.phase());
    }

    @Test
    void resultSupportsRomansFullDiceConstructorAndLegacyStandardConstructorWithoutDuplicateValue() {
        DiceRoll dice = new DiceRoll(6, 1, 0);
        TurnRoll cancelled = new TurnRoll(dice, true);
        assertSame(dice, cancelled.dice());
        assertEquals(6, cancelled.value());
        assertTrue(cancelled.cancelled());
        assertFalse(cancelled.ultraBoost());
        assertEquals(new TurnRoll(new DiceRoll(4, 0, 4), false), new TurnRoll(4, false));
        assertThrows(IllegalArgumentException.class, () -> new TurnRoll(new DiceRoll(5, 2, 5), true));
        assertThrows(NullPointerException.class, () -> new TurnRoll((DiceRoll) null, false));
    }
}

package Model.game;

import Model.dice.DiceRoll;
import Model.dice.DiceStrategy;
import Model.dice.Die;
import Model.player.Player;
import Model.player.PlayerColor;

import org.junit.jupiter.api.Test;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class TurnManagerSurpriseTest {
    private static final List<PlayerColor> COLORS = List.of(
            PlayerColor.GREEN, PlayerColor.YELLOW, PlayerColor.BLUE, PlayerColor.RED);
    private Die sequence(int... faces) {
        var values = new ArrayDeque<Integer>();
        for (int face : faces) values.add(face);
        return () -> { assertFalse(values.isEmpty(), "Unexpected die draw"); return values.removeFirst(); };
    }
    private TurnManager turns(int count, Die normal, DiceStrategy special) {
        return new TurnManager(COLORS.subList(0, count).stream().map(c -> new Player(c.name(), c)).toList(),
                normal, new Random() { @Override public int nextInt(int bound) { return 0; } }, special);
    }
    private void apply(TurnManager turns, boolean ultra) {
        PlayerColor active = turns.currentPlayer().color();
        turns.pauseForEffect();
        if (ultra) turns.grantUltraBoostTurn(active);
        else turns.skipNextTurn(active);
        turns.resumeAfterEffect();
        turns.completeTurn(active);
    }
    private void pass(TurnManager turns) {
        PlayerColor active = turns.currentPlayer().color();
        turns.roll(active);
        turns.completeTurn(active);
    }

    @Test
    void skipsOneClockwiseOpportunityAndThenResumesForTwoThreeAndFourPlayers() {
        for (int count = 2; count <= 4; count++) {
            TurnManager t = turns(count, () -> 1, () -> fail("No special roll expected"));
            t.roll(PlayerColor.GREEN);
            t.pauseForEffect();
            t.skipNextTurn(PlayerColor.GREEN);
            t.skipNextTurn(PlayerColor.GREEN); // Same next-turn penalty does not stack.
            t.resumeAfterEffect();
            t.completeTurn(PlayerColor.GREEN);
            assertEquals(COLORS.get(1), t.currentPlayer().color());
            for (int i = 1; i < count; i++) pass(t);
            assertEquals(COLORS.get(1), t.currentPlayer().color(), "Green was skipped once");
            for (int i = 1; i < count; i++) pass(t);
            assertEquals(PlayerColor.GREEN, t.currentPlayer().color(), "Green now plays normally");
        }
    }

    @Test
    void skipConsumesTheImmediateSixBonusWithoutAlsoSkippingTheNextClockwiseRound() {
        TurnManager t = turns(2, sequence(6, 1), () -> fail("No special roll expected"));
        t.roll(PlayerColor.GREEN);
        apply(t, false);
        assertEquals(PlayerColor.YELLOW, t.currentPlayer().color());
        pass(t);
        assertEquals(PlayerColor.GREEN, t.currentPlayer().color());
    }

    @Test
    void specialRollAfterOneOrTwoNormalSixesNeitherCountsNorResetsTheNormalCounter() {
        for (int priorSixes : new int[]{1, 2}) {
            for (int specialStandard : new int[]{1, 6}) {
                AtomicInteger specialCalls = new AtomicInteger();
                TurnManager t = turns(2, () -> 6, () -> {
                    specialCalls.incrementAndGet();
                    return new DiceRoll(specialStandard, 2, specialStandard);
                });
                for (int i = 0; i < priorSixes; i++) {
                    assertFalse(t.roll(PlayerColor.GREEN).cancelled());
                    if (i < priorSixes - 1) t.completeTurn(PlayerColor.GREEN);
                }
                apply(t, true);
                assertTrue(t.isUltraBoostTurn());
                var special = t.roll(PlayerColor.GREEN);
                assertTrue(special.ultraBoost());
                assertFalse(special.cancelled());
                t.completeTurn(PlayerColor.GREEN);
                assertFalse(t.isUltraBoostTurn());
                assertEquals(PlayerColor.GREEN, t.currentPlayer().color());
                for (int i = priorSixes; i < 3; i++) {
                    TurnRoll next = t.roll(PlayerColor.GREEN);
                    assertEquals(i == 2, next.cancelled());
                    if (!next.cancelled()) t.completeTurn(PlayerColor.GREEN);
                }
                assertEquals(PlayerColor.YELLOW, t.currentPlayer().color());
                assertEquals(1, specialCalls.get());
            }
        }
    }

    @Test
    void specialSixAwardsAnOrdinaryTurnAndRestoresTheOrdinaryDiceStrategy() {
        TurnManager t = turns(2, sequence(1, 2), () -> new DiceRoll(6, 6, 30));
        t.roll(PlayerColor.GREEN);
        apply(t, true);
        assertEquals(30, t.roll(PlayerColor.GREEN).dice().distance());
        t.completeTurn(PlayerColor.GREEN);
        assertEquals(PlayerColor.GREEN, t.currentPlayer().color());
        assertFalse(t.isUltraBoostTurn());
        assertEquals(new TurnRoll(2, false), t.roll(PlayerColor.GREEN));
        t.completeTurn(PlayerColor.GREEN);
        assertEquals(PlayerColor.YELLOW, t.currentPlayer().color());
    }

    @Test
    void separatelyEarnedNormalAndSpecialSixBonusesAreNotLost() {
        TurnManager t = turns(2, sequence(6, 1, 1), () -> new DiceRoll(6, 2, 6));
        t.roll(PlayerColor.GREEN);
        apply(t, true);
        t.roll(PlayerColor.GREEN);
        t.completeTurn(PlayerColor.GREEN);
        assertEquals(PlayerColor.GREEN, t.currentPlayer().color());
        assertFalse(t.roll(PlayerColor.GREEN).ultraBoost());
        t.completeTurn(PlayerColor.GREEN);
        assertEquals(PlayerColor.GREEN, t.currentPlayer().color(), "The separately earned ordinary turn remains");
        t.roll(PlayerColor.GREEN);
        t.completeTurn(PlayerColor.GREEN);
        assertEquals(PlayerColor.YELLOW, t.currentPlayer().color());
    }

    @Test
    void aSpecialTurnCanGrantAnotherSpecialTurnWithoutMakingTheModePermanent() {
        AtomicInteger specialCalls = new AtomicInteger();
        TurnManager t = turns(2, () -> 1, () -> {
            specialCalls.incrementAndGet(); return new DiceRoll(1, 2, 1);
        });
        t.roll(PlayerColor.GREEN);
        apply(t, true);
        for (int i = 0; i < 3; i++) {
            assertTrue(t.roll(PlayerColor.GREEN).ultraBoost());
            if (i < 2) apply(t, true);
            else t.completeTurn(PlayerColor.GREEN);
        }
        assertEquals(3, specialCalls.get());
        assertEquals(PlayerColor.YELLOW, t.currentPlayer().color());
        assertFalse(t.isUltraBoostTurn());
    }

    @Test
    void allPlayersWithSkipFlagsAreSkippedIterativelyAndBecomeEligibleAgain() {
        TurnManager t = turns(3, () -> 1, () -> fail("No special roll expected"));
        for (PlayerColor color : COLORS.subList(0, 3)) {
            assertEquals(color, t.currentPlayer().color());
            t.roll(color);
            apply(t, false);
        }
        assertEquals(PlayerColor.GREEN, t.currentPlayer().color());
        pass(t);
        assertEquals(PlayerColor.YELLOW, t.currentPlayer().color());
    }

    @Test
    void finishingDiscardsAnyQueuedBonusAndDoesNotLeaveUltraModeActive() {
        for (int count : new int[]{2, 3}) {
            TurnManager t = turns(count, () -> 6, () -> fail("No special roll should be used"));
            t.roll(PlayerColor.GREEN);
            t.pauseForEffect();
            t.grantUltraBoostTurn(PlayerColor.GREEN);
            t.resumeAfterEffect();
            t.completeTurn(PlayerColor.GREEN, true);
            assertFalse(t.isUltraBoostTurn());
            if (count == 2) assertEquals(TurnPhase.GAME_OVER, t.phase());
            else assertEquals(PlayerColor.YELLOW, t.currentPlayer().color());
        }
    }

    @Test
    void effectSchedulingAndRollsRequireTheCorrectPlayerAndPhase() {
        TurnManager t = turns(2, () -> 1, () -> new DiceRoll(1, 2, 1));
        assertThrows(IllegalStateException.class, () -> t.grantUltraBoostTurn(PlayerColor.GREEN));
        assertThrows(IllegalStateException.class, () -> t.skipNextTurn(PlayerColor.GREEN));
        t.roll(PlayerColor.GREEN);
        t.pauseForEffect();
        assertThrows(IllegalStateException.class, () -> t.grantUltraBoostTurn(PlayerColor.YELLOW));
        assertThrows(IllegalStateException.class, () -> t.skipNextTurn(PlayerColor.YELLOW));
        assertThrows(IllegalStateException.class, () -> t.roll(PlayerColor.GREEN));
        t.grantUltraBoostTurn(PlayerColor.GREEN);
        t.resumeAfterEffect();
        t.completeTurn(PlayerColor.GREEN);
        t.roll(PlayerColor.GREEN);
        assertThrows(IllegalStateException.class, () -> t.roll(PlayerColor.GREEN));
    }
}

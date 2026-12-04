package Model.dice;

import Model.game.TurnRoll;

import org.junit.jupiter.api.Test;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class UltraBoostStrategyTest {
    @Test
    void rollsEachDieExactlyOnceAndCalculatesAllThirtySixCombinations() {
        for (int standard = 1; standard <= 6; standard++) {
            for (int special = 1; special <= 6; special++) {
                int s = standard, u = special;
                AtomicInteger standardCalls = new AtomicInteger(), specialCalls = new AtomicInteger();
                var strategy = new UltraBoostStrategy(() -> { standardCalls.incrementAndGet(); return s; },
                        () -> { specialCalls.incrementAndGet(); return u; });
                assertEquals(new DiceRoll(s, u, s * (u - 1)), strategy.rollDice());
                assertEquals(1, standardCalls.get());
                assertEquals(1, specialCalls.get());
            }
        }
    }

    @Test
    void ultraDieMapsAllSixUniformInputsToFacesAndSupportsReproducibleSequences() {
        for (int input = 0; input < 6; input++) {
            int value = input;
            var die = new UltraBoostDie(new Random() {
                @Override public int nextInt(int bound) { assertEquals(6, bound); return value; }
            });
            assertEquals(input + 1, die.roll());
        }
        var first = new UltraBoostDie(new Random(42));
        var second = new UltraBoostDie(new Random(42));
        for (int i = 0; i < 1000; i++) {
            int face = first.roll();
            assertEquals(face, second.roll());
            assertTrue(face >= 1 && face <= 6);
        }
        assertThrows(NullPointerException.class, () -> new UltraBoostDie(null));
    }

    @Test
    void rejectsMissingDiceAndInvalidFacesRatherThanTreatingZeroAsAnAbsentSpecialDie() {
        assertThrows(NullPointerException.class, () -> new UltraBoostStrategy(null, () -> 1));
        assertThrows(NullPointerException.class, () -> new UltraBoostStrategy(() -> 1, null));
        for (int invalid : new int[]{0, 7}) {
            assertThrows(IllegalStateException.class, () -> new UltraBoostStrategy(() -> invalid, () -> 1).rollDice());
            assertThrows(IllegalStateException.class, () -> new UltraBoostStrategy(() -> 1, () -> invalid).rollDice());
        }
    }

    @Test
    void turnResultRetainsCompatibilityAndRejectsInconsistentSpecialData() {
        assertEquals(new TurnRoll(4, false), new TurnRoll(new DiceRoll(4, 0, 4), false, false));
        var special = new TurnRoll(new DiceRoll(6, 6, 30), false, true);
        assertTrue(special.ultraBoost());
        assertEquals(30, special.dice().distance());
        assertThrows(IllegalArgumentException.class, () -> new TurnRoll(new DiceRoll(6, 6, 30), true, true));
        assertEquals(6, special.value(), "Standard value is derived from DiceRoll, never stored twice");
        assertThrows(IllegalArgumentException.class, () -> new TurnRoll(new DiceRoll(4, 0, 4), false, true));
        assertThrows(IllegalArgumentException.class, () -> new TurnRoll(new DiceRoll(4, 3, 7), false, true));
    }
}

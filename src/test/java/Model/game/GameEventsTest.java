package Model.game;

import Model.player.Player;
import Model.player.PlayerColor;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GameEventsTest {
    private static final Player GREEN = new Player("Green", PlayerColor.GREEN);

    private final GameEvents events = new GameEvents();
    private final List<String> log = new ArrayList<>();

    @Test
    void eventsPublishedByAListenerAreDeliveredAfterTheCurrentOnes() {
        events.add(new GameListener() {
            @Override public void turnPassed(Player next) {
                log.add("first: turn");
                events.publish(List.of(listener -> listener.gameOver(List.of())));
            }
            @Override public void gameOver(List<Player> ranking) { log.add("first: over"); }
        });
        events.add(new GameListener() {
            @Override public void turnPassed(Player next) { log.add("second: turn"); }
            @Override public void gameOver(List<Player> ranking) { log.add("second: over"); }
        });

        events.publish(List.of(listener -> listener.turnPassed(GREEN)));

        assertEquals(List.of("first: turn", "second: turn", "first: over", "second: over"), log);
    }

    @Test
    void aListenerAddedDuringDeliveryReceivesOnlyLaterEvents() {
        GameListener late = new GameListener() {
            @Override public void turnPassed(Player next) { log.add("late"); }
        };
        events.add(new GameListener() {
            @Override public void turnPassed(Player next) {
                log.add("early");
                events.add(late);
            }
        });

        events.publish(List.of(listener -> listener.turnPassed(GREEN)));
        assertEquals(List.of("early"), log);

        events.publish(List.of(listener -> listener.turnPassed(GREEN)));
        assertEquals(List.of("early", "early", "late"), log);
    }

    @Test
    void aFailingListenerDropsTheRemainingEventsButLaterOnesStillArrive() {
        boolean[] fail = {true};
        events.add(new GameListener() {
            @Override public void turnPassed(Player next) {
                if (fail[0]) throw new IllegalStateException("listener failed");
                log.add("turn");
            }
            @Override public void gameOver(List<Player> ranking) { log.add("over"); }
        });

        assertThrows(IllegalStateException.class, () -> events.publish(List.of(
                listener -> listener.turnPassed(GREEN), listener -> listener.gameOver(List.of()))));
        assertTrue(log.isEmpty());

        fail[0] = false;
        events.publish(List.of(listener -> listener.turnPassed(GREEN)));
        assertEquals(List.of("turn"), log);
    }
}

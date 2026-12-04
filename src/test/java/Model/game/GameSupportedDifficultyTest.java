package Model.game;

import Model.Difficulty;
import Model.player.Player;
import Model.player.PlayerColor;
import Model.question.StubQuestionBank;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class GameSupportedDifficultyTest {
    private final List<Player> players = List.of(new Player("Razi", PlayerColor.GREEN), new Player("Roman", PlayerColor.RED));

    @Test
    void easyAndMediumAreSupportedHardIsNot() {
        assertTrue(Game.isSupported(Difficulty.EASY));
        assertTrue(Game.isSupported(Difficulty.MEDIUM));
        assertFalse(Game.isSupported(Difficulty.HARD));
        assertThrows(NullPointerException.class, () -> Game.isSupported(null));
    }

    @Test
    void bankConstructorAcceptsSupportedDifficultiesAndRejectsUnsupportedOnes() {
        for (Difficulty difficulty : Difficulty.values()) {
            if (Game.isSupported(difficulty)) {
                assertEquals(difficulty, new Game(players, difficulty, new StubQuestionBank()).difficulty());
            } else {
                assertThrows(IllegalArgumentException.class, () -> new Game(players, difficulty, new StubQuestionBank()), difficulty.name());
            }
        }
    }
}

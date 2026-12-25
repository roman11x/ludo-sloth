package View.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import View.game.BoardLayoutPane.Arrangement;
import View.game.BoardLayoutPane.Plan;

/** Checks how the game screen shares a window between the board and the side panel. No window is opened. */
class BoardLayoutPaneTest {

    private static final int EASY = 15;
    private static final int MEDIUM = 17;
    private static final int HARD = 19;
    // What is left of the smallest window, 500×480, inside the borders and title bar of Windows
    private static final double SMALLEST_WIDTH = 484;
    private static final double SMALLEST_HEIGHT = 441;

    @ParameterizedTest
    @CsvSource({
            // The window the application opens with, and a full HD one
            "1024, 661, BESIDE",
            "1920, 1040, BESIDE",
            // Too low for the full panel, though wide enough
            "800, 561, SLIM",
            "1000, 450, SLIM",
            "484, 441, SLIM",
            // Too narrow for a panel beside the board
            "560, 800, BELOW",
            "484, 1000, BELOW"})
    void choosesTheArrangementFromTheWindow(double width, double height, Arrangement expected) {
        assertEquals(expected, BoardLayoutPane.plan(width, height, HARD).arrangement());
    }

    @ParameterizedTest
    @ValueSource(ints = {EASY, MEDIUM, HARD})
    void boardKeepsReadableSquaresInTheSmallestWindow(int gridSize) {
        Plan plan = BoardLayoutPane.plan(SMALLEST_WIDTH, SMALLEST_HEIGHT, gridSize);
        assertTrue(plan.boardSize() >= gridSize * BoardLayoutPane.MIN_CELL, plan.toString());
    }

    @Test
    void boardAndPanelAlwaysFitTheWindow() {
        for (int gridSize : new int[]{EASY, MEDIUM, HARD}) {
            for (double width = SMALLEST_WIDTH; width <= 2000; width += 7) {
                for (double height = SMALLEST_HEIGHT; height <= 1200; height += 7) {
                    Plan plan = BoardLayoutPane.plan(width, height, gridSize);
                    String window = width + "×" + height + ", grid " + gridSize + ": " + plan;
                    assertTrue(plan.boardSize() >= gridSize * BoardLayoutPane.MIN_CELL, window);
                    assertTrue(plan.boardSize() + plan.sideWidth() <= width, window);
                    assertTrue(plan.boardSize() <= height, window);
                }
            }
        }
    }

    @Test
    void compactWindowGetsTheLargerOfTheTwoBoards() {
        // Growing taller at the same width, the panel moves below only once that enlarges the board
        double before = 0;
        for (double height = SMALLEST_HEIGHT; height <= 1200; height++) {
            Plan plan = BoardLayoutPane.plan(560, height, HARD);
            assertTrue(plan.boardSize() >= before, "The board shrank at height " + height);
            before = plan.boardSize();
        }
        assertEquals(560 - 16, before);
    }
}

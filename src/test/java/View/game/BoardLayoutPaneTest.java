package View.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import View.game.BoardLayoutPane.Arrangement;
import View.game.BoardLayoutPane.Plan;
import javafx.geometry.Bounds;
import javafx.scene.layout.Region;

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
            // Full HD and 2560×1440 screens, less the title bar and taskbar
            "1920, 1001, LARGE",
            "2560, 1360, LARGE",
            // The window the application opens with
            "1024, 661, BESIDE",
            "1366, 700, BESIDE",
            // High enough for the large panel, but it would take too much from the board
            "1200, 1001, BESIDE",
            // Too low for the full panel, though wide enough
            "800, 561, SLIM",
            "1000, 450, SLIM",
            "484, 441, SLIM",
            // Too narrow for a panel beside the board
            "560, 800, BELOW",
            "621, 1000, BELOW",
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
            for (double width = SMALLEST_WIDTH; width <= 2600; width += 7) {
                for (double height = SMALLEST_HEIGHT; height <= 1500; height += 7) {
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

    @Test
    void oneMorePixelOfWidthDoesNotHalveTheBoard() {
        // The full panel used to return as soon as it left a barely readable board: 604, then 323
        double narrower = BoardLayoutPane.plan(620, 1000, HARD).boardSize();
        double wider = BoardLayoutPane.plan(621, 1000, HARD).boardSize();
        assertTrue(wider >= narrower, narrower + " became " + wider);
    }

    @ParameterizedTest
    @ValueSource(ints = {EASY, MEDIUM, HARD})
    void enlargingTheWindowNeverCostsTheBoardMoreThanTheAllowedPart(int gridSize) {
        for (double height = SMALLEST_HEIGHT; height <= 1500; height += 13) {
            for (double width = SMALLEST_WIDTH; width <= 2600; width++) {
                assertBoardKept(width, height, width + 1, height, gridSize);
            }
        }
        for (double width = SMALLEST_WIDTH; width <= 2600; width += 13) {
            for (double height = SMALLEST_HEIGHT; height <= 1500; height++) {
                assertBoardKept(width, height, width, height + 1, gridSize);
            }
        }
    }

    @ParameterizedTest
    @CsvSource({
            // The window the application opens with on a Full HD screen and on a smaller one, then a
            // full-screen laptop at 125 % and Full HD, all less the music bar
            "1200, 707",
            "1200, 580",
            "1536, 660",
            "1920, 866"})
    void masterSlothKeepsHisPlaceAndSizeWhateverTheTurnShows(double width, double height) {
        Region dice = new Region();
        Region messages = new Region();
        Region sloth = new Region();
        BoardLayoutPane pane = new BoardLayoutPane(new Region(), new Region(), dice, messages, new Region(), sloth,
                arrangement -> { });
        pane.setGridSize(MEDIUM);
        pane.resize(width, height);
        pane.layout();
        Bounds alone = sloth.getBoundsInParent();

        dice.setPrefHeight(280);
        messages.setPrefHeight(400);
        pane.layout();

        assertTrue(sloth.isVisible());
        assertEquals(alone, sloth.getBoundsInParent());
        assertTrue(alone.getMinX() >= dice.getBoundsInParent().getMaxX() && alone.getMaxX() <= width, alone.toString());
    }

    private static void assertBoardKept(double width, double height, double newWidth, double newHeight, int gridSize) {
        double before = BoardLayoutPane.plan(width, height, gridSize).boardSize();
        double after = BoardLayoutPane.plan(newWidth, newHeight, gridSize).boardSize();
        // One pixel more than the allowed part, because the window itself changed by one
        if (after < before * (1 - BoardLayoutPane.MAX_BOARD_LOSS) - 1) {
            fail("From " + width + "×" + height + " to " + newWidth + "×" + newHeight + " the board went from "
                    + before + " to " + after);
        }
    }
}

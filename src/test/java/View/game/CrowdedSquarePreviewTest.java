package View.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import View.game.CrowdedSquarePreview.Piece;

/** Checks when the enlarged pieces are shown and where. No window is opened. */
class CrowdedSquarePreviewTest {

    // Sizes on the board as BoardView draws them: five to seven pieces, two to four, and one
    private static final double DENSE = 0.28;
    private static final double SHARED = 0.425;
    private static final double SINGLE = 0.75;
    private static final double SMALLEST_SQUARE = 17;

    @Test
    void sharedSquaresAreEnlargedOnlyWhileTheirPiecesAreTooSmall() {
        assertTrue(CrowdedSquarePreview.isNeeded(pieces(7, DENSE), SMALLEST_SQUARE));
        assertTrue(CrowdedSquarePreview.isNeeded(pieces(2, SHARED), SMALLEST_SQUARE));
        assertTrue(CrowdedSquarePreview.isNeeded(pieces(5, DENSE), 35));
        assertFalse(CrowdedSquarePreview.isNeeded(pieces(2, SHARED), 35));
        assertFalse(CrowdedSquarePreview.isNeeded(pieces(7, DENSE), 70));
    }

    @Test
    void emptyAndSinglePieceSquaresAreNeverEnlarged() {
        assertFalse(CrowdedSquarePreview.isNeeded(List.of(), SMALLEST_SQUARE));
        assertFalse(CrowdedSquarePreview.isNeeded(pieces(1, SINGLE), 10));
    }

    @Test
    void previewTouchesTheSquareWithoutCoveringIt() {
        // Above it when there is room
        assertEquals(100, CrowdedSquarePreview.topFor(200, 17, 100));
        // Below it in the rows at the top
        assertEquals(51, CrowdedSquarePreview.topFor(34, 17, 100));
    }

    private static List<Piece> pieces(int count, double diameter) {
        return Collections.nCopies(count, new Piece("red", 1, diameter, false, false, () -> { }));
    }
}

package Model.board;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class HardLayoutTest {
    @Test
    void unfinishedLayoutRejectsBothBuildEntryPointsInsteadOfReturningAnEmptyBoard() {
        BoardLayout layout = new HardLayout();
        UnsupportedOperationException randomBuild = assertThrows(
                UnsupportedOperationException.class, () -> layout.build());
        UnsupportedOperationException seededBuild = assertThrows(
                UnsupportedOperationException.class, () -> layout.build(new Random(42)));

        assertTrue(randomBuild.getMessage().contains("Hard board layout is not implemented"));
        assertEquals(randomBuild.getMessage(), seededBuild.getMessage());
    }

    @Test
    void publicHardFactoriesReportTheUnimplementedLayout() {
        UnsupportedOperationException randomBuild = assertThrows(
                UnsupportedOperationException.class, () -> Board.createHard());
        UnsupportedOperationException seededBuild = assertThrows(
                UnsupportedOperationException.class, () -> Board.createHard(new Random(42)));

        assertTrue(randomBuild.getMessage().contains("Hard board layout is not implemented"));
        assertEquals(randomBuild.getMessage(), seededBuild.getMessage());
    }

    @Test
    void nullRandomIsRejectedByTheSharedConstructionContract() {
        assertThrows(NullPointerException.class, () -> Board.createHard(null));
        assertThrows(NullPointerException.class, () -> new HardLayout().build(null));
    }
}

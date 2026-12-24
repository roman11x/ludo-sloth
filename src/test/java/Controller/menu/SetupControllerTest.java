package Controller.menu;

import Model.Difficulty;
import Model.game.Game;
import Model.player.PlayerColor;
import Model.player.PlayerSetup;
import Model.question.QuestionBank;
import Model.question.StubQuestionBank;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class SetupControllerTest {
    private static final QuestionBank BANK = new StubQuestionBank();

    @Test
    void acceptsTwoThreeAndFourPlayersPreservingNameColorPairs() {
        List<String> names = List.of("Razi", "Roman", "Maor", "Fourth");
        List<String> colors = List.of("Blue", "Red", "Green", "Yellow");
        for (int count = 2; count <= 4; count++) {
            var result = SetupController.parseAndValidateSetup(names.subList(0, count), colors.subList(0, count));
            assertTrue(result.errors().isEmpty());
            assertEquals(count, result.players().size());
            assertEquals(new PlayerSetup("Razi", PlayerColor.BLUE), result.players().getFirst());
            assertEquals(new PlayerSetup("Roman", PlayerColor.RED), result.players().get(1));
        }
    }

    @Test
    void normalizesNamesAndColorsWithoutChangingTheFormValues() {
        List<String> names = new ArrayList<>(List.of("  Razi  ", " Roman "));
        List<String> colors = new ArrayList<>(List.of(" blue ", "rED"));
        var result = SetupController.parseAndValidateSetup(names, colors);
        assertTrue(result.errors().isEmpty());
        assertEquals(List.of(new PlayerSetup("Razi", PlayerColor.BLUE), new PlayerSetup("Roman", PlayerColor.RED)), result.players());
        assertEquals(List.of("  Razi  ", " Roman "), names);
        assertEquals(List.of(" blue ", "rED"), colors);
        names.clear(); colors.clear();
        assertEquals(2, result.players().size());
        assertThrows(UnsupportedOperationException.class, () -> result.players().clear());
    }

    @Test
    void reportsEveryInvalidNameWithItsPlayerNumberAndReturnsNoPartialSetup() {
        var result = SetupController.parseAndValidateSetup(List.of("  ", "Ra,zi"), List.of("Red", "Blue"));
        assertEquals(2, result.errors().size());
        assertTrue(result.errors().get(0).startsWith("Player 1:"));
        assertTrue(result.errors().get(1).startsWith("Player 2:"));
        assertTrue(result.players().isEmpty());
    }

    @Test
    void rejectsDuplicateNamesAfterTrimmingIgnoringCase() {
        var result = SetupController.parseAndValidateSetup(List.of(" Razi ", "razi"), List.of("Red", "Blue"));
        assertEquals(List.of("Please use unique player names"), result.errors());
        assertTrue(result.players().isEmpty());
    }

    @Test
    void rejectsDuplicateColorsAndCanReportBothDuplicateErrors() {
        var result = SetupController.parseAndValidateSetup(List.of("Razi", "Roman"), List.of("RED", "red"));
        assertEquals(List.of("Please use unique player colors"), result.errors());
        var both = SetupController.parseAndValidateSetup(List.of("Razi", "razi"), List.of("Red", "red"));
        assertEquals(List.of("Please use unique player names", "Please use unique player colors"), both.errors());
        assertTrue(both.players().isEmpty());
    }

    @Test
    void reportsUnknownColorAsUserInputError() {
        var result = SetupController.parseAndValidateSetup(List.of("Razi", "Roman"), List.of("Purple", "Red"));
        assertEquals(List.of("Player 1: Please select Red, Green, Yellow or Blue"), result.errors());
        assertTrue(result.players().isEmpty());
    }

    @Test
    void rejectsMissingColorPairAndParticipantCountsOutsideTwoToFour() {
        var mismatch = SetupController.parseAndValidateSetup(List.of("Razi", "Roman"), List.of("Red"));
        assertEquals(List.of("Each player needs exactly one color"), mismatch.errors());
        assertTrue(mismatch.players().isEmpty());
        for (int count : new int[]{0, 1, 5}) {
            List<String> names = new ArrayList<>();
            List<String> colors = new ArrayList<>();
            for (int i = 0; i < count; i++) { names.add("Player " + i); colors.add("Red"); }
            var result = SetupController.parseAndValidateSetup(names, colors);
            List<String> expected = count == 5
                    ? List.of("Please add between 2 and 4 players", "Please use unique player colors")
                    : List.of("Please add between 2 and 4 players");
            assertEquals(expected, result.errors());
            assertTrue(result.players().isEmpty());
        }
    }

    @Test
    void correctedInputIsAcceptedAfterAnEarlierFailedAttempt() {
        List<String> names = new ArrayList<>(List.of("", "Roman"));
        List<String> colors = List.of("Green", "Red");
        var invalid = SetupController.parseAndValidateSetup(names, colors);
        names.set(0, "Razi");
        var corrected = SetupController.parseAndValidateSetup(names, colors);
        assertFalse(invalid.errors().isEmpty());
        assertTrue(corrected.errors().isEmpty());
        assertEquals("Razi", corrected.players().getFirst().name());
    }

    @Test
    void validatesExplicitEasyDifficultyLikeTheExistingSetup() {
        var names = List.of("Razi", "Roman");
        var colors = List.of("Green", "Red");
        assertEquals(SetupController.parseAndValidateSetup(names, colors),
                SetupController.parseAndValidateSetup(names, colors, Difficulty.EASY));
    }

    @Test
    void missingDifficultyReturnsValidationErrorInsteadOfFallingBackToEasy() {
        var result = SetupController.parseAndValidateSetup(List.of("Razi", "Roman"),
                List.of("Green", "Red"), null);
        assertEquals(List.of("Please select a difficulty"), result.errors());
        assertTrue(result.players().isEmpty());
    }

    @Test
    void convertsTheScreensDifficultyNamesAndRejectsAnythingElse() {
        assertEquals(Difficulty.EASY, SetupController.parseDifficulty("Easy"));
        assertEquals(Difficulty.MEDIUM, SetupController.parseDifficulty("Medium"));
        assertEquals(Difficulty.MEDIUM, SetupController.parseDifficulty(" medium "));
        assertEquals(Difficulty.HARD, SetupController.parseDifficulty(" hard "));
        for (String other : new String[]{null, "", "Expert"}) {
            assertNull(SetupController.parseDifficulty(other), String.valueOf(other));
        }
        var none = SetupController.parseAndValidateSetup(List.of("Razi", "Roman"), List.of("Green", "Red"),
                SetupController.parseDifficulty(null));
        assertEquals(List.of("Please select a difficulty"), none.errors());
    }

    @Test
    void easyGameStartsWithTheChosenPlayersAndKeepsThemFixed() {
        List<String> names = new ArrayList<>(List.of("Razi", "Roman"));
        List<String> colours = new ArrayList<>(List.of("Blue", "Red"));
        var input = SetupController.parseAndValidateSetup(names, colours, SetupController.parseDifficulty("Easy"));
        Game game = SetupController.createGame(input.players(), Difficulty.EASY, BANK);
        names.set(0, "Changed");
        colours.set(0, "Green");
        assertEquals(Difficulty.EASY, game.difficulty());
        assertEquals(2, game.players().size());
        assertTrue(game.players().stream().anyMatch(p -> p.name().equals("Razi") && p.color() == PlayerColor.BLUE));
        assertTrue(game.players().stream().anyMatch(p -> p.name().equals("Roman") && p.color() == PlayerColor.RED));
        assertThrows(UnsupportedOperationException.class, () -> game.players().clear());
    }

    @Test
    void mediumStartsAMediumGame() {
        var input = SetupController.parseAndValidateSetup(List.of("Razi", "Roman"), List.of("Blue", "Red"),
                Difficulty.MEDIUM);
        assertTrue(input.errors().isEmpty());
        Game game = SetupController.createGame(input.players(), Difficulty.MEDIUM, BANK);
        assertEquals(Difficulty.MEDIUM, game.difficulty());
        assertEquals(2, game.players().size());
    }

    @Test
    void hardStartsWithItsSelectedDifficultyAndOuterBoard() {
        var input = SetupController.parseAndValidateSetup(List.of("Razi", "Roman"),
                List.of("Blue", "Red"), SetupController.parseDifficulty("Hard"));
        assertTrue(input.errors().isEmpty());
        Game game = SetupController.createGame(input.players(), Difficulty.HARD, BANK);
        assertNotNull(game);
        assertEquals(Difficulty.HARD, game.difficulty());
        assertEquals(188, game.routes().get(PlayerColor.BLUE).size());
        assertEquals(new Model.board.Position(18, 18), game.board().startFor(PlayerColor.BLUE));
    }

    @Test
    void changingTheDifficultyRemovesOnlyTheAvailabilityWarning() {
        String warning = SetupController.boardNotAvailableMessage(Difficulty.MEDIUM);
        List<String> shown = List.of("Player 1: Please enter a name", warning, "Please use unique player colors");
        assertEquals(List.of("Player 1: Please enter a name", "Please use unique player colors"),
                SetupController.withoutWarning(shown, warning));
    }

    @Test
    void aPanelWithOnlyTheAvailabilityWarningIsEmptyAfterTheDifficultyChanges() {
        String warning = SetupController.boardNotAvailableMessage(Difficulty.MEDIUM);
        List<String> remaining = SetupController.withoutWarning(List.of(warning), warning);
        assertTrue(remaining.isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> remaining.add("x"));
    }

    @Test
    void otherFailuresToCreateAGameAreNotHiddenAsAnUnavailableBoard() {
        // One player passes no setup validation here, so the game itself rejects it
        List<PlayerSetup> onePlayer = List.of(new PlayerSetup("Razi", PlayerColor.BLUE));
        assertThrows(IllegalArgumentException.class, () -> SetupController.createGame(onePlayer, Difficulty.EASY, BANK));
    }
}

package Controller.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import Model.board.Position;
import Model.dice.DiceRoll;
import Model.game.Game;
import Model.game.GameBuilder;
import Model.game.MoveCandidate;
import Model.game.SurpriseEvent;
import Model.game.TurnRoll;
import Model.player.Piece;
import Model.player.Player;
import Model.player.PlayerColor;
import View.sound.SoundEffect;

class GameSoundsTest {

    private Game game;
    private List<Position> route;

    @BeforeEach
    void newGame() {
        game = new GameBuilder(List.of(new Player("Maya", PlayerColor.RED), new Player("Omer", PlayerColor.GREEN))).build();
        route = game.routes().get(PlayerColor.RED).positions();
    }

    @ParameterizedTest
    @CsvSource(nullValues = "none", value = {
            // die, special die, cancelled, roll before, can move, sound
            "3, 0, false, 6,    true,  none",
            "3, 0, false, none, false, NO_MOVE",
            "6, 0, false, none, true,  SIX",
            "6, 0, false, 5,    false, SIX",
            "6, 0, false, 6,    true,  DOUBLE_SIX",
            "6, 6, false, none, true,  DOUBLE_SIX",
            "5, 6, false, none, true,  none",
            "6, 6, true,  6,    false, THIRD_SIX"})
    void aRollHasTheSoundOfTheMostSpecialThingAboutIt(int die, int special, boolean cancelled, Integer before,
                                                      boolean canMove, SoundEffect expected) {
        TurnRoll roll = new TurnRoll(new DiceRoll(die, special, die), cancelled);
        TurnRoll previous = before == null ? null : new TurnRoll(new DiceRoll(before, 0, before), false);
        assertEquals(Optional.ofNullable(expected), GameSounds.forRoll(roll, previous, canMove));
    }

    @Test
    void leavingTheCastleHasItsOwnSound() {
        GameSounds.Move sound = move(piece(1), castleOf(piece(1)), route.getFirst());
        assertEquals(SoundEffect.LEAVE_CASTLE, sound.start());
        assertNull(sound.step());
    }

    @Test
    void thePieceWalksWithItsColoursInstrumentForwardAndBackward() {
        place(piece(1), 5);
        GameSounds.Move forward = move(piece(1), route.get(3), route.get(5));
        assertEquals(new GameSounds.Move(null, SoundEffect.STEP_RED, null, false), forward);
        assertTrue(move(piece(1), route.get(8), route.get(5)).backward());
    }

    @Test
    void theSecondPieceOnASquareMakesABlockAndTheThirdDoesNot() {
        place(piece(1), 5);
        place(piece(2), 5);
        assertEquals(SoundEffect.DOUBLE_BLOCK, move(piece(2), route.get(3), route.get(5)).landing());
        place(piece(3), 5);
        assertNull(move(piece(3), route.get(3), route.get(5)).landing());
    }

    @Test
    void homeIsHeardAndTwoPiecesOnTheHomePathAreNoBlock() {
        place(piece(1), route.size() - 1);
        assertEquals(SoundEffect.PIECE_HOME, move(piece(1), route.get(50), route.getLast()).landing());
        place(piece(2), route.size() - 2);
        place(piece(3), route.size() - 2);
        assertNull(move(piece(3), route.get(50), route.get(route.size() - 2)).landing());
    }

    @Test
    void aPieceSentBackDoesNotWalk() {
        GameSounds.Move sound = move(piece(1), route.get(5), castleOf(piece(1)));
        assertEquals(GameSounds.Move.TO_CASTLE, sound);
    }

    @Test
    void theTuneRisesForwardFallsBackwardAndGoesRound() {
        assertTrue(GameSounds.note(1, false) > GameSounds.note(0, false));
        assertTrue(GameSounds.note(1, true) < GameSounds.note(0, true));
        for (int step = 0; step < 30; step++) {
            // A lower note lasts longer, and would run into the next step
            assertTrue(GameSounds.note(step, true) >= 0 && GameSounds.note(step, true) <= 12);
            assertTrue(GameSounds.note(step, false) >= 0 && GameSounds.note(step, false) <= 12);
        }
    }

    @Test
    void aLongWalkGetsSofter() {
        assertEquals(1, GameSounds.gain(0));
        assertTrue(GameSounds.gain(5) < GameSounds.gain(1));
        assertEquals(GameSounds.gain(10), GameSounds.gain(29));
    }

    @ParameterizedTest
    @EnumSource(SurpriseEvent.class)
    void aSurpriseSoundsAsGoodOrBadAsItIs(SurpriseEvent event) {
        boolean bad = Set.of(SurpriseEvent.RETURN_TO_CASTLE, SurpriseEvent.MOVE_BACK_THREE,
                SurpriseEvent.SKIP_NEXT_TURN).contains(event);
        assertEquals(bad ? SoundEffect.BAD_SURPRISE : SoundEffect.GOOD_SURPRISE, GameSounds.forSurprise(event));
    }

    private Piece piece(int number) {
        return game.players().stream().filter(player -> player.color() == PlayerColor.RED)
                .findFirst().orElseThrow().pieces().get(number - 1);
    }

    private Position castleOf(Piece piece) {
        return game.board().occupancy().entrySet().stream().filter(entry -> entry.getValue().contains(piece))
                .findFirst().orElseThrow().getKey();
    }

    private void place(Piece piece, int routeIndex) {
        game.board().movePiece(piece, castleOf(piece), route.get(routeIndex));
    }

    private GameSounds.Move move(Piece piece, Position from, Position to) {
        return GameSounds.forMove(game, new MoveCandidate(piece, from, List.of(to)));
    }
}

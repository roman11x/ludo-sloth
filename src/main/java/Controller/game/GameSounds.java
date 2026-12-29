package Controller.game;

import java.util.List;
import java.util.Optional;

import Model.board.Position;
import Model.board.Square;
import Model.board.SquareType;
import Model.game.Game;
import Model.game.MoveCandidate;
import Model.game.SurpriseEvent;
import Model.game.TurnRoll;
import Model.player.PlayerColor;
import View.sound.SoundEffect;

/** Chooses the sounds of a game: which one goes with a roll, a move or a surprise. */
final class GameSounds {

    // The tune of a walking piece, in semitones above its first note. It goes round, so that a move
    // of 25 squares does not end in a squeak
    private static final int[] TUNE = {0, 2, 4, 7, 9, 7, 4, 2};
    private static final int SOFTENING_STEPS = 10;
    private static final float SOFTEST = 0.65f;
    private static final int SIX = 6;

    private GameSounds() {
    }

    /**
     * The sounds of one move. Each may be null.
     *
     * @param start   as the piece leaves
     * @param step    on every square it reaches
     * @param landing on the last square, instead of a step
     */
    record Move(SoundEffect start, SoundEffect step, SoundEffect landing, boolean backward) {

        static final Move TO_CASTLE = new Move(SoundEffect.SENT_TO_CASTLE, null, null, false);
    }

    /**
     * The sound of dice that have landed; none for an ordinary roll that can be played.
     *
     * @param previous the same player's roll before this one, or null if someone else rolled last
     */
    static Optional<SoundEffect> forRoll(TurnRoll roll, TurnRoll previous, boolean canMove) {
        if (roll.cancelled()) {
            return Optional.of(SoundEffect.THIRD_SIX);
        }
        if (roll.value() == SIX) {
            boolean two = roll.dice().specialRoll() == SIX || previous != null && previous.value() == SIX;
            return Optional.of(two ? SoundEffect.DOUBLE_SIX : SoundEffect.SIX);
        }
        return canMove ? Optional.empty() : Optional.of(SoundEffect.NO_MOVE);
    }

    /** The sounds of a move the game has just made, before its animation starts. */
    static Move forMove(Game game, MoveCandidate move) {
        PlayerColor color = move.piece().color();
        Square from = game.board().squareAt(move.source());
        Square to = game.board().squareAt(move.destination());
        if (to.type() == SquareType.CASTLE) {
            return Move.TO_CASTLE;
        }
        SoundEffect landing = landing(to, color);
        if (from.type() == SquareType.CASTLE) {
            return new Move(SoundEffect.LEAVE_CASTLE, null, landing, false);
        }
        List<Position> route = game.routes().get(color).positions();
        boolean backward = route.indexOf(move.destination()) < route.indexOf(move.source());
        return new Move(null, step(color), landing, backward);
    }

    private static SoundEffect landing(Square square, PlayerColor color) {
        return switch (square.type()) {
            case FINISHING -> SoundEffect.PIECE_HOME;
            // Nobody else can reach these, so two pieces here block no one
            case HOME_PATH, CASTLE -> null;
            // The second piece makes the Double Block; a third one changes nothing
            default -> square.pieces().stream().filter(piece -> piece.color() == color).count() == 2
                    ? SoundEffect.DOUBLE_BLOCK : null;
        };
    }

    /** Every player walks with an instrument of their own. */
    private static SoundEffect step(PlayerColor color) {
        return switch (color) {
            case RED -> SoundEffect.STEP_RED;
            case GREEN -> SoundEffect.STEP_GREEN;
            case YELLOW -> SoundEffect.STEP_YELLOW;
            case BLUE -> SoundEffect.STEP_BLUE;
        };
    }

    /** The note of a step, in semitones. A piece that walks backward starts at the top and goes down. */
    static int note(int step, boolean backward) {
        return TUNE[(backward ? step + TUNE.length / 2 : step) % TUNE.length];
    }

    /** Long walks become softer over their first steps. */
    static float gain(int step) {
        return 1 - (1 - SOFTEST) * Math.min(step, SOFTENING_STEPS) / SOFTENING_STEPS;
    }

    static SoundEffect forSurprise(SurpriseEvent event) {
        return switch (event) {
            case MOVE_TO_FINISH, EXTRA_ULTRA_TURN, MOVE_OPPONENT_BACKWARD -> SoundEffect.GOOD_SURPRISE;
            case RETURN_TO_CASTLE, MOVE_BACK_THREE, SKIP_NEXT_TURN -> SoundEffect.BAD_SURPRISE;
        };
    }
}

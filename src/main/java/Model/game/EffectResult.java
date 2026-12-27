package Model.game;

import Model.player.Piece;

import java.util.Optional;

/**
 * What happened when {@link SquareEffects} worked on a question or surprise. {@link Game} announces
 * it, and only a {@link Completed} result ends the effect; after the others the turn stays paused.
 */
sealed interface EffectResult {

    /** What a surprise does to the active player's coming turns. */
    enum TurnEffect {
        NONE,
        /** The player loses their next turn (SPC-005). */
        SKIP_NEXT_TURN,
        /** The player gets an immediate extra turn with the UltraBoost die (SPC-006). */
        EXTRA_ULTRA_BOOST_TURN
    }

    /**
     * The effect is over, whether or not anything moved.
     *
     * @param piece the affected piece, which may belong to an opponent
     * @param move that piece's move, or empty if it stayed where it was
     * @param capture the piece captured by that move, or empty
     * @param turnEffect how the active player's turns change
     */
    record Completed(Piece piece, Optional<MoveCandidate> move, Optional<PieceMover.Capture> capture,
                     TurnEffect turnEffect) implements EffectResult {

        /** The effect is over and the piece stayed where it was. */
        static Completed withoutMove(Piece piece, TurnEffect turnEffect) {
            return new Completed(piece, Optional.empty(), Optional.empty(), turnEffect);
        }
    }

    /** The player must choose an opponent, or one of the chosen opponent's pieces (SPC-002). */
    record ChoiceRequired(PendingOpponentMove choice) implements EffectResult { }

    /** No opponent can use this roll (SPC-003); the effect ends once the player acknowledges it. */
    record Cancelled(PendingSquareEffect effect, int roll) implements EffectResult { }
}

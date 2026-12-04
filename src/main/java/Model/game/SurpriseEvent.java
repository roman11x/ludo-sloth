package Model.game;

/** The six Surprise outcomes; selecting an event does not execute its effect. */
public enum SurpriseEvent {
    MOVE_TO_FINISH,
    MOVE_OPPONENT_BACKWARD,
    RETURN_TO_CASTLE,
    MOVE_BACK_THREE,
    SKIP_NEXT_TURN,
    EXTRA_ULTRA_TURN
}

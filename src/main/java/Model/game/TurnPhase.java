package Model.game;

/** The action currently expected from the active player. */
public enum TurnPhase {
    /** The active player must roll. */
    WAITING_FOR_ROLL,
    /** A roll is waiting; the player must pick one of the legal moves. */
    WAITING_FOR_MOVE,
    /** The moved piece landed on a question or surprise square; its effect must be resolved first. */
    WAITING_FOR_EFFECT,
    /** All but one player have finished; no more actions are accepted. */
    GAME_OVER
}

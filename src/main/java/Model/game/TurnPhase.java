package Model.game;

/** The action currently expected from the active player. */
public enum TurnPhase {
    WAITING_FOR_ROLL,
    WAITING_FOR_MOVE,
    WAITING_FOR_EFFECT,
    GAME_OVER
}

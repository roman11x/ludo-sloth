package Model;

/**
 * Game difficulty levels (FR-003). The difficulty decides the board ({@code BoardLayout}) and the
 * dice ({@code DiceStrategy}, FR-013). Hard is not playable yet: see {@code Game.isSupported}.
 */
public enum Difficulty {
    EASY,
    MEDIUM,
    HARD
}

package Model.player;

import java.util.Objects;

/**
 * Fixed piece identity. Its location is stored in the board's occupancy.
 *
 * @param color the owner's color
 * @param number 1 to 4, unique among one player's pieces
 */
public record Piece(PlayerColor color, int number) {
    /** @throws IllegalArgumentException if {@code number} is not 1 to 4 */
    public Piece {
        Objects.requireNonNull(color, "color");
        if (number < 1 || number > 4) {
            throw new IllegalArgumentException("Piece number must be between 1 and 4");
        }
    }
}

package Model.board;

import Model.player.PlayerColor;

import java.util.List;
import java.util.Objects;

/**
 * One color's fixed coordinate sequence from Start through Home Path to Finish.
 * Castle cells, piece locations and movement rules are not part of the route.
 *
 * <p>The order is the clockwise movement order (FR-036), and it already turns off at the color's
 * arrows onto the inner path and its Home Path (FR-037). A piece's progress is therefore its index
 * in {@link #positions()}; moving backward walks the same list in reverse (FR-068).
 * Routes are built by {@link PlayerRouteFactory}.
 */
public final class PlayerRoute {
    private final PlayerColor color;
    private final List<Position> positions;

    /**
     * @param color the color whose pieces follow this route
     * @param positions the coordinates in movement order, Start first and Finish last; copied
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if {@code positions} is empty
     */
    public PlayerRoute(PlayerColor color, List<Position> positions) {
        this.color = Objects.requireNonNull(color, "color");

        Objects.requireNonNull(positions, "positions");
        if (positions.isEmpty()) {
            throw new IllegalArgumentException("Route cannot be empty");
        }

        this.positions = List.copyOf(positions);
    }

    /** @return the color whose pieces follow this route */
    public PlayerColor color() {
        return color;
    }

    /** @return the route in movement order (index 0 is Start, the last index is Finish); unmodifiable */
    public List<Position> positions() {
        return positions;
    }

    /** @return the color's Start Square, the first position of the route */
    public Position start() {
        return positions.getFirst();
    }

    /** @return the Finishing Square, the last position of the route */
    public Position finish() {
        return positions.getLast();
    }

    /** @return the number of positions from Start to Finish, both included */
    public int size() {
        return positions.size();
    }
}

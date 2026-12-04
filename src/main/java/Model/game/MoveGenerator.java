package Model.game;

import Model.board.Board;
import Model.board.PlayerRoute;
import Model.board.Position;
import Model.board.Square;
import Model.board.SquareColor;
import Model.board.SquareType;
import Model.dice.DiceRoll;
import Model.player.Piece;
import Model.player.PlayerColor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Generates forward roll candidates and backward effect candidates from fixed routes and occupancy.
 * Does not move pieces or filter captures, opposing blocks or protected squares.
 * Castle exit is one move to Start on a Standard 6; overshoots and completed
 * pieces have no candidate. DiceRoll separates the Standard face from the shared-path distance.
 */
public final class MoveGenerator {
    private final Map<PlayerColor, PlayerRoute> routes;

    /**
     * @param routes each color's route; copied
     * @throws IllegalArgumentException if a route is stored under a different color
     */
    public MoveGenerator(Map<PlayerColor, PlayerRoute> routes) {
        this.routes = Map.copyOf(routes);
        this.routes.forEach((color, route) -> {
            if (route.color() != color) {
                throw new IllegalArgumentException("Route color does not match its key");
            }
        });
    }

    /**
     * The caller supplies the current player's color and Standard-die result.
     * Only that color's placed pieces are considered, so 2-4 player games use
     * the same method. Candidates are returned in piece-number order.
     */
    public List<MoveCandidate> generate(Board board, PlayerColor currentPlayer, int dieResult) {
        return generate(board, currentPlayer, new DiceRoll(dieResult, DiceRoll.NO_SPECIAL_DIE, dieResult));
    }

    /** Separate Standard result from shared-path distance; Castle and Home use Standard only. */
    public List<MoveCandidate> generate(Board board, PlayerColor currentPlayer, DiceRoll dice) {
        Objects.requireNonNull(board, "board");
        Objects.requireNonNull(currentPlayer, "currentPlayer");
        Objects.requireNonNull(dice, "dice");
        PlayerRoute route = routes.get(currentPlayer);
        if (route == null) throw new IllegalArgumentException("Missing route for " + currentPlayer);

        List<MoveCandidate> candidates = new ArrayList<>();
        for (var entry : board.occupancy().entrySet()) {
            Position source = entry.getKey();
            Square square = board.squareAt(source);
            for (Piece piece : entry.getValue()) {
                if (piece.color() != currentPlayer) continue;
                if (square.type() == SquareType.CASTLE) {
                    if (square.associatedColor() != SquareColor.fromPlayerColor(currentPlayer)) {
                        throw new IllegalStateException("Piece is in another color's Castle");
                    }
                    if (dice.standardRoll() == 6) {
                        candidates.add(new MoveCandidate(piece, source, List.of(route.start())));
                    }
                    continue;
                }
                int sourceIndex = route.positions().indexOf(source);
                if (sourceIndex < 0) {
                    throw new IllegalStateException("Piece is outside its route: " + piece);
                }
                int distance = square.type() == SquareType.HOME_PATH ? dice.standardRoll() : dice.distance();
                if (distance == 0 || distance > route.size() - 1 - sourceIndex) continue;
                int destinationIndex = sourceIndex + distance;
                candidates.add(new MoveCandidate(piece, source,
                        route.positions().subList(sourceIndex + 1, destinationIndex + 1)));
            }
        }
        candidates.sort(Comparator.comparingInt(candidate -> candidate.piece().number()));
        return List.copyOf(candidates);
    }

    /** Forward effect distance is independent of the Standard die; Castle exit is not an effect move. */
    public Optional<MoveCandidate> generateForwardEffect(Board board, Piece piece, int steps) {
        Objects.requireNonNull(board, "board");
        Objects.requireNonNull(piece, "piece");
        if (steps < 0) throw new IllegalArgumentException("Forward steps must not be negative");
        PlayerRoute route = routes.get(piece.color());
        if (route == null) throw new IllegalArgumentException("Missing route for " + piece.color());
        Position source = board.occupancy().entrySet().stream()
                .filter(entry -> entry.getValue().contains(piece)).map(Map.Entry::getKey)
                .findFirst().orElseThrow(() -> new IllegalStateException("Piece is not on this board: " + piece));
        Square square = board.squareAt(source);
        if (square.type() == SquareType.CASTLE) {
            if (square.associatedColor() != SquareColor.fromPlayerColor(piece.color())) {
                throw new IllegalStateException("Piece is in another color's Castle");
            }
            return Optional.empty();
        }
        int index = route.positions().indexOf(source);
        if (index < 0) throw new IllegalStateException("Piece is outside its route: " + piece);
        if (steps == 0 || steps > route.size() - 1 - index) return Optional.empty();
        return Optional.of(new MoveCandidate(piece, source,
                route.positions().subList(index + 1, index + steps + 1)));
    }

    /**
     * Proposes a backward effect move for one placed piece, in reverse route order.
     * The path excludes the source, includes the destination and stops at Start.
     * Zero distance, Castle, Start and completed pieces produce no candidate.
     * Does not change occupancy or filter blocks, capture or special-square effects.
     *
     * @throws IllegalArgumentException if steps is negative or the piece's route is missing
     * @throws IllegalStateException if the piece is unplaced or outside its own route/Castle
     */
    public Optional<MoveCandidate> generateBackward(Board board, Piece piece, int steps) {
        Objects.requireNonNull(board, "board");
        Objects.requireNonNull(piece, "piece");
        if (steps < 0) throw new IllegalArgumentException("Backward steps must not be negative");
        PlayerRoute route = routes.get(piece.color());
        if (route == null) throw new IllegalArgumentException("Missing route for " + piece.color());

        Position source = board.occupancy().entrySet().stream()
                .filter(entry -> entry.getValue().contains(piece))
                .map(Map.Entry::getKey)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Piece is not on this board: " + piece));
        Square sourceSquare = board.squareAt(source);
        if (sourceSquare.type() == SquareType.CASTLE) {
            if (sourceSquare.associatedColor() != SquareColor.fromPlayerColor(piece.color())) {
                throw new IllegalStateException("Piece is in another color's Castle");
            }
            return Optional.empty();
        }
        int sourceIndex = route.positions().indexOf(source);
        if (sourceIndex < 0) throw new IllegalStateException("Piece is outside its route: " + piece);
        if (steps == 0 || sourceIndex == 0 || sourceIndex == route.size() - 1) {
            return Optional.empty();
        }

        int destinationIndex = Math.max(0, sourceIndex - steps);
        List<Position> path = new ArrayList<>();
        for (int index = sourceIndex - 1; index >= destinationIndex; index--) {
            path.add(route.positions().get(index));
        }
        return Optional.of(new MoveCandidate(piece, source, path));
    }

}

package Model.game;

import Model.board.Board;
import Model.board.Square;
import Model.board.SquareType;
import Model.dice.Die;
import Model.player.Piece;
import Model.player.Player;
import Model.player.PlayerColor;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * The choices of one "move an opponent back" surprise (SPC-002 to SPC-004): the player picks an
 * opponent, the Standard die is rolled once, and the player picks one of that opponent's pieces.
 * <p>
 * If the picked opponent can't move, another is picked with the same roll. If no opponent can move,
 * the event is cancelled. This class works out the choices; it doesn't move pieces.
 */
final class OpponentChoice {
    private final Board board;
    private final MoveGenerator moveGenerator;
    private final MoveRules moveRules;
    private final PieceMover pieceMover;
    private final Die standardDie;
    private PendingOpponentMove pending;
    private OptionalInt cancelledRoll = OptionalInt.empty();

    OpponentChoice(Board board, MoveGenerator moveGenerator, MoveRules moveRules, PieceMover pieceMover,
                   Die standardDie) {
        this.board = board;
        this.moveGenerator = moveGenerator;
        this.moveRules = moveRules;
        this.pieceMover = pieceMover;
        this.standardDie = Objects.requireNonNull(standardDie, "standardDie");
    }

    /** The choice so far, or empty if this event isn't in progress. */
    Optional<PendingOpponentMove> pending() {
        return Optional.ofNullable(pending);
    }

    /** The roll that no opponent could use, or empty if the event isn't cancelled. */
    OptionalInt cancelledRoll() {
        return cancelledRoll;
    }

    /** Starts the event without rolling: the player picks an opponent first. */
    PendingOpponentMove begin(long effectId, List<Player> opponents) {
        pending = new PendingOpponentMove(effectId, opponents, null, 0, Map.of());
        return pending;
    }

    /** @throws IllegalStateException if this event isn't waiting for a choice for that effect */
    void requireWaiting(long effectId) {
        if (pending == null || pending.effectId() != effectId || cancelledRoll.isPresent()) {
            throw new IllegalStateException("No matching opponent selection");
        }
    }

    /**
     * Picks an opponent and rolls the die, unless it was already rolled for this event.
     *
     * @return the updated choice, or empty if no opponent can move, which cancels the event
     * @throws IllegalArgumentException if that color isn't one of the opponents
     * @throws IllegalStateException if the picked opponent can already move, or the die is invalid
     */
    Optional<PendingOpponentMove> chooseOpponent(PlayerColor color) {
        Objects.requireNonNull(color, "color");
        Player opponent = pending.opponents().stream().filter(player -> player.color() == color)
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Choose a participating unfinished opponent"));
        if (!pending.moves().isEmpty()) {
            throw new IllegalStateException("Choose a piece of the selected opponent before continuing");
        }
        int roll = pending.roll() == 0 ? rollOnce() : pending.roll();
        int steps = PendingOpponentMove.stepsFor(roll);
        Map<PlayerColor, List<MoveCandidate>> moves = new EnumMap<>(PlayerColor.class);
        for (Player player : pending.opponents()) {
            moves.put(player.color(), backwardMoves(player, steps));
        }
        pending = new PendingOpponentMove(pending.effectId(), pending.opponents(), opponent, roll, moves);
        if (moves.values().stream().allMatch(List::isEmpty)) {
            cancelledRoll = OptionalInt.of(roll);
            return Optional.empty();
        }
        return Optional.of(pending);
    }

    /** SPC-004: this roll neither grants a six bonus nor changes the normal six counter. */
    private int rollOnce() {
        int roll = standardDie.roll();
        if (roll < 1 || roll > 6) throw new IllegalStateException("Standard die returned a value outside 1-6");
        return roll;
    }

    /**
     * The picked piece's move, checked again against the board.
     *
     * @throws IllegalArgumentException if that piece isn't one of the choices
     * @throws IllegalStateException if no opponent was picked yet, or the board changed since
     */
    MoveCandidate moveOf(Piece piece) {
        Objects.requireNonNull(piece, "piece");
        if (pending.roll() == 0) throw new IllegalStateException("Choose an opponent before choosing a piece");
        MoveCandidate stored = pending.moves().stream().filter(move -> move.piece().equals(piece)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Piece is not an eligible choice for this opponent"));
        if (!backwardMoves(pending.selectedOpponent(), pending.steps()).contains(stored)) {
            throw new IllegalStateException("The choice no longer matches the board");
        }
        return stored;
    }

    private List<MoveCandidate> backwardMoves(Player opponent, int steps) {
        List<MoveCandidate> moves = new ArrayList<>();
        for (Piece piece : opponent.pieces()) {
            Square square = board.squareAt(pieceMover.positionOf(piece));
            if (square.type() == SquareType.CASTLE || square.type() == SquareType.HOME_PATH
                    || square.type() == SquareType.FINISHING) continue;
            moveGenerator.generateBackward(board, piece, steps)
                    .flatMap(candidate -> moveRules.legalEventMove(board, candidate)).ifPresent(moves::add);
        }
        return moves;
    }

    /** Ends the event, whether it moved a piece or was cancelled. */
    void clear() {
        pending = null;
        cancelledRoll = OptionalInt.empty();
    }
}

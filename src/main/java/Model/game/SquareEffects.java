package Model.game;

import Model.board.Board;
import Model.board.PlayerRoute;
import Model.board.Position;
import Model.board.Square;
import Model.board.SquareType;
import Model.dice.Die;
import Model.game.EffectResult.Completed;
import Model.game.EffectResult.TurnEffect;
import Model.player.Piece;
import Model.player.Player;
import Model.player.PlayerColor;
import Model.question.Question;
import Model.question.QuestionPicker;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Handles the question or surprise square a piece landed on, from the landing until the effect is
 * over. At most one effect is pending, and every call names it by its id, so a late or repeated
 * reply is rejected without changing anything.
 * <p>
 * It moves pieces, but knows nothing about turns, ranking or listeners: each step returns an
 * {@link EffectResult} and {@link Game} does the rest. If the effect's move lands on another
 * special square, Game begins a new effect.
 */
final class SquareEffects {
    private static final int BACK_THREE = 3;

    private final Board board;
    private final Map<PlayerColor, PlayerRoute> routes;
    private final MoveGenerator moveGenerator;
    private final MoveRules moveRules;
    private final PieceMover pieceMover;
    private final QuestionPicker questionPicker;
    private final SurpriseEventSelector surpriseEventSelector;
    private final OpponentChoice opponentChoice;
    private long lastId;
    private PendingSquareEffect pending;
    private Question question;
    private PendingSurpriseEffect surprise;

    SquareEffects(Board board, Map<PlayerColor, PlayerRoute> routes, MoveGenerator moveGenerator, MoveRules moveRules,
                  PieceMover pieceMover, Die standardDie, QuestionPicker questionPicker,
                  SurpriseEventSelector surpriseEventSelector) {
        this.board = board;
        this.routes = routes;
        this.moveGenerator = moveGenerator;
        this.moveRules = moveRules;
        this.pieceMover = pieceMover;
        this.questionPicker = Objects.requireNonNull(questionPicker, "questionPicker");
        this.surpriseEventSelector = Objects.requireNonNull(surpriseEventSelector, "surpriseEventSelector");
        this.opponentChoice = new OpponentChoice(board, moveGenerator, moveRules, pieceMover, standardDie);
    }

    static boolean hasEffect(Square square) {
        return square.type() == SquareType.QUESTION || square.type() == SquareType.SURPRISE;
    }

    /**
     * Starts the effect of the square that {@code piece} landed on, and picks the question for a
     * question square.
     *
     * @param player the player whose turn it is; the piece may be an opponent's
     */
    PendingSquareEffect begin(Player player, Piece piece, Square square) {
        pending = new PendingSquareEffect(++lastId, player, piece, square);
        if (square.type() == SquareType.QUESTION) {
            question = questionPicker.pickQuestion(square.questionDifficulty());
        }
        return pending;
    }

    Optional<PendingSquareEffect> pending() {
        return Optional.ofNullable(pending);
    }

    Optional<Question> question() {
        return Optional.ofNullable(question);
    }

    Optional<PendingOpponentMove> opponentChoice() {
        return opponentChoice.pending();
    }

    OptionalInt cancelledRoll() {
        return opponentChoice.cancelledRoll();
    }

    // Questions

    /** Checks an answer without resolving the question. */
    boolean isCorrect(long id, int answerIndex) {
        requirePending(id);
        if (question == null) {
            throw new IllegalStateException("No pending question");
        }
        if (answerIndex < 0 || answerIndex >= question.answers().size()) {
            throw new IllegalArgumentException("Got: " + answerIndex + ", valid indexes are between 0 and "
                    + (question.answers().size() - 1));
        }
        return answerIndex == question.correctIndex();
    }

    /** Moves the landing piece forward for a right answer and backward for a wrong one (QST-005). */
    EffectResult answer(long id, int answerIndex) {
        boolean correct = isCorrect(id, answerIndex);
        int steps = question.difficulty().steps();
        return moveBySteps(id, pending.piece(), correct ? steps : -steps);
    }

    // Surprises

    /** Draws the event the first time, and returns the same one until the effect is over (SPC-001). */
    PendingSurpriseEffect prepareSurprise(long id) {
        PendingSquareEffect effect = requirePending(id);
        requireStillLanded(effect);
        if (effect.square().type() != SquareType.SURPRISE) {
            throw new IllegalArgumentException("The pending square is not a Surprise");
        }
        if (surprise == null) {
            SurpriseEvent event = surpriseEventSelector.select();
            int backwardSteps = event == SurpriseEvent.MOVE_BACK_THREE
                    ? legalMove(effect.piece(), -BACK_THREE).map(move -> move.path().size()).orElse(0) : 0;
            surprise = new PendingSurpriseEffect(effect, event, backwardSteps);
        }
        return surprise;
    }

    /**
     * Carries out the prepared event, or ends a cancelled one that the player has now seen.
     *
     * @param unfinishedPlayers the players whose pieces haven't all finished
     */
    EffectResult confirmSurprise(long id, List<Player> unfinishedPlayers) {
        SurpriseEvent event = requirePrepared(id).event();
        return cancelledRoll().isPresent() ? endCancelled(id) : resolveSurprise(id, event, unfinishedPlayers);
    }

    EffectResult resolveSurprise(long id, SurpriseEvent event, List<Player> unfinishedPlayers) {
        PendingSquareEffect effect = requirePending(id);
        requireNoOpponentChoice();
        Objects.requireNonNull(event, "event");
        if (surprise != null && event != surprise.event()) {
            throw new IllegalArgumentException("Event differs from the cached selection");
        }
        if (effect.square().type() != SquareType.SURPRISE) {
            throw new IllegalArgumentException("A Surprise event requires a pending Surprise square");
        }
        return switch (event) {
            case MOVE_BACK_THREE -> moveBySteps(id, effect.piece(), -BACK_THREE);
            case MOVE_TO_FINISH -> transfer(effect, routes.get(effect.piece().color()).finish());
            case RETURN_TO_CASTLE -> transfer(effect, pieceMover.castleSlotFor(effect.piece()));
            case MOVE_OPPONENT_BACKWARD -> beginOpponentChoice(id, unfinishedPlayers);
            case SKIP_NEXT_TURN -> changeTurns(effect, TurnEffect.SKIP_NEXT_TURN);
            case EXTRA_ULTRA_TURN -> changeTurns(effect, TurnEffect.EXTRA_ULTRA_BOOST_TURN);
        };
    }

    private Completed changeTurns(PendingSquareEffect effect, TurnEffect turnEffect) {
        requireStillLanded(effect);
        return complete(Completed.withoutMove(effect.piece(), turnEffect));
    }

    /**
     * FR-065: a direct transfer ignores blocks and the distance on the way. Both destinations belong
     * to the piece, so this never captures.
     */
    private Completed transfer(PendingSquareEffect effect, Position destination) {
        requireStillLanded(effect);
        MoveCandidate move = new MoveCandidate(effect.piece(), effect.square().position(), List.of(destination));
        pieceMover.transfer(move);
        return complete(new Completed(effect.piece(), Optional.of(move), Optional.empty(), TurnEffect.NONE));
    }

    // Surprise: move an opponent back

    EffectResult.ChoiceRequired beginOpponentChoice(long id, List<Player> unfinishedPlayers) {
        PendingSquareEffect effect = requirePending(id);
        requireNoOpponentChoice();
        if (surprise != null && surprise.event() != SurpriseEvent.MOVE_OPPONENT_BACKWARD) {
            throw new IllegalStateException("The selected event is not opponent movement");
        }
        if (effect.square().type() != SquareType.SURPRISE) {
            throw new IllegalArgumentException("Opponent movement requires a pending Surprise");
        }
        requireStillLanded(effect);
        List<Player> opponents = unfinishedPlayers.stream()
                .filter(player -> player.color() != effect.player().color()).toList();
        return new EffectResult.ChoiceRequired(opponentChoice.begin(id, opponents));
    }

    /** @throws IllegalStateException if the prepared event isn't "move an opponent back" */
    void requireOpponentEvent(long id) {
        if (requirePrepared(id).event() != SurpriseEvent.MOVE_OPPONENT_BACKWARD) {
            throw new IllegalStateException("The selected event is not opponent movement");
        }
    }

    EffectResult chooseOpponent(long id, PlayerColor color) {
        PendingSquareEffect effect = requireOpponentChoice(id);
        Optional<PendingOpponentMove> updated = opponentChoice.chooseOpponent(color);
        return updated.isPresent() ? new EffectResult.ChoiceRequired(updated.get())
                : new EffectResult.Cancelled(effect, cancelledRoll().orElseThrow());
    }

    Completed moveOpponentPiece(long id, Piece piece) {
        requireOpponentChoice(id);
        return move(piece, Optional.of(opponentChoice.moveOf(piece)));
    }

    /** Ends an effect that was cancelled because no opponent could move. */
    Completed endCancelled(long id) {
        PendingSquareEffect effect = requirePending(id);
        if (cancelledRoll().isEmpty()) throw new IllegalStateException("The event is not cancelled");
        return complete(Completed.withoutMove(effect.piece(), TurnEffect.NONE));
    }

    // Shared steps

    /**
     * Moves a piece as far as the rules allow, forward for positive steps and backward for negative.
     * A piece that can't move stays, and the effect still ends, so its square isn't triggered again.
     *
     * @param piece the landing piece, or for a surprise also an opponent's piece moving backward
     */
    Completed moveBySteps(long id, Piece piece, int steps) {
        PendingSquareEffect effect = requirePending(id);
        requireNoOpponentChoice();
        Objects.requireNonNull(piece, "affectedPiece");
        if (steps == Integer.MIN_VALUE) throw new IllegalArgumentException("Effect distance is too large");
        if (effect.square().type() == SquareType.QUESTION && !piece.equals(effect.piece())) {
            throw new IllegalArgumentException("A Question affects its landing piece only");
        }
        if (steps > 0 && !piece.equals(effect.piece())) {
            throw new IllegalArgumentException("Only the landing piece can move forward for this effect");
        }
        if (board.occupancy().values().stream().noneMatch(pieces -> pieces.contains(piece))) {
            throw new IllegalArgumentException("Piece does not belong to a participant");
        }
        requireStillLanded(effect);
        return move(piece, legalMove(piece, steps));
    }

    private Optional<MoveCandidate> legalMove(Piece piece, int steps) {
        Optional<MoveCandidate> proposed = steps < 0
                ? moveGenerator.generateBackward(board, piece, -steps)
                : moveGenerator.generateForwardEffect(board, piece, steps);
        return proposed.flatMap(move -> moveRules.legalEventMove(board, move));
    }

    private Completed move(Piece piece, Optional<MoveCandidate> move) {
        Optional<PieceMover.Capture> capture = move.flatMap(pieceMover::move);
        return complete(new Completed(piece, move, capture, TurnEffect.NONE));
    }

    /** Clears everything about the pending effect once its result is known. */
    private Completed complete(Completed result) {
        pending = null;
        question = null;
        surprise = null;
        opponentChoice.clear();
        return result;
    }

    private PendingSquareEffect requirePending(long id) {
        if (pending == null || pending.id() != id) {
            throw new IllegalStateException("No matching pending square effect");
        }
        return pending;
    }

    private PendingSurpriseEffect requirePrepared(long id) {
        requireStillLanded(requirePending(id));
        if (surprise == null) {
            throw new IllegalStateException("No selected Surprise for this request");
        }
        return surprise;
    }

    private PendingSquareEffect requireOpponentChoice(long id) {
        PendingSquareEffect effect = requirePending(id);
        opponentChoice.requireWaiting(id);
        requireStillLanded(effect);
        return effect;
    }

    private void requireNoOpponentChoice() {
        if (opponentChoice.pending().isPresent()) {
            throw new IllegalStateException("Complete the pending opponent selection first");
        }
    }

    private void requireStillLanded(PendingSquareEffect effect) {
        if (!board.piecesAt(effect.square().position()).contains(effect.piece())) {
            throw new IllegalStateException("The pending landing no longer matches the board");
        }
    }
}

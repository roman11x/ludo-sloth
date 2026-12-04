package Controller;

import Model.board.SquareType;
import Model.game.Game;
import Model.game.GameListener;
import Model.game.MoveCandidate;
import Model.game.PendingOpponentMove;
import Model.game.PendingSquareEffect;
import Model.game.PendingSurpriseEffect;
import Model.game.SurpriseEvent;
import Model.player.Piece;
import Model.player.Player;
import Model.question.Question;
import java.util.List;
import java.util.Objects;
import java.util.function.IntConsumer;

/**
 * Coordinates modal input against real Game requests; no JavaFX dependency, dice or movement rules.
 * <p>
 * It listens to {@link Game}. When a piece lands on a question or surprise square, it locks the
 * board, opens the matching dialog through {@link Screen}, and sends the player's choice back to
 * Game with the effect's id. For a question it first calls {@code checkQuestionAnswer} to show
 * whether the answer was right and, if not, the correct choice (UI-044); Continue then calls
 * {@code answerQuestion}. When no effect is pending any more, it closes the dialogs and unlocks
 * the board.
 */
public final class SquareEffectController implements GameListener {
    /** Dialog adapter: the concrete adapter converts model data into the View's plain values. */
    public interface Screen {
        void surprise(PendingSurpriseEffect effect, Runnable onContinue);
        void opponents(PendingSurpriseEffect effect, PendingOpponentMove choice, List<Player> offered, IntConsumer onChoose);
        void pieces(PendingSurpriseEffect effect, PendingOpponentMove choice, IntConsumer onChoose);
        void cancelled(PendingSurpriseEffect effect, int roll, Runnable onContinue);
        void question(Player player, Question question, IntConsumer onAnswer);
        void feedback(boolean correct, int correctNumber, String nextStep, Runnable onContinue);
        void close();
    }

    private final Game game;
    private final Screen screen;
    private final Runnable lock;
    private final Runnable unlock;
    private boolean stopped;
    private long activeId;
    private long revision;

    /**
     * Starts listening to the game. If an effect is already pending, its dialog opens again with
     * the same question or event.
     *
     * @param game the game whose effects to handle
     * @param screen the dialogs
     * @param lock called when a dialog opens, so the board and Roll button ignore input
     * @param unlock called when no effect is pending any more
     */
    public SquareEffectController(Game game, Screen screen, Runnable lock, Runnable unlock) {
        this.game = Objects.requireNonNull(game, "game");
        this.screen = Objects.requireNonNull(screen, "screen");
        this.lock = Objects.requireNonNull(lock, "lock");
        this.unlock = Objects.requireNonNull(unlock, "unlock");
        game.addListener(this);
        // Reopening a controller uses the same cached selection, not another random event.
        game.pendingSquareEffect().ifPresent(effect -> {
            if (effect.square().type() == SquareType.QUESTION) {
                game.pendingQuestion().ifPresent(q -> questionRequired(effect.id(), effect.player(), effect.piece(), q));
            } else squareEffectRequired(effect);
        });
    }

    @Override public void squareEffectRequired(PendingSquareEffect effect) {
        if (!current(effect.id()) || effect.square().type() != SquareType.SURPRISE) return;
        PendingSurpriseEffect selected = game.prepareSurpriseEffect(effect.id());
        if (selected.event() == SurpriseEvent.MOVE_OPPONENT_BACKWARD) {
            if (game.opponentCancellationRoll().isPresent()) opponentMoveCancelled(effect, game.opponentCancellationRoll().getAsInt());
            else if (game.pendingOpponentMove().isPresent()) opponentMoveRequired(game.pendingOpponentMove().orElseThrow());
            else game.confirmSurpriseEffect(effect.id());
        } else {
            long token = present(effect.id());
            screen.surprise(selected, once(token, () -> {
                screen.close();
                game.confirmSurpriseEffect(effect.id());
            }));
        }
    }

    @Override public void opponentMoveRequired(PendingOpponentMove choice) {
        if (!current(choice.effectId())) return;
        PendingSurpriseEffect selected = game.prepareSurpriseEffect(choice.effectId());
        long token = present(choice.effectId());
        if (choice.roll() == 0 || choice.moves().isEmpty()) {
            List<Player> offered = choice.roll() == 0 ? choice.opponents() : choice.opponents().stream()
                    .filter(p -> !choice.movesByOpponent().get(p.color()).isEmpty()).toList();
            screen.opponents(selected, choice, offered, index -> {
                if (index < 0 || index >= offered.size()) return;
                once(token, () -> {
                    screen.close();
                    game.chooseSurpriseOpponent(choice.effectId(), offered.get(index).color());
                }).run();
            });
        } else {
            screen.pieces(selected, choice, number -> {
                var piece = choice.moves().stream().map(MoveCandidate::piece).filter(p -> p.number() == number).findFirst();
                if (piece.isEmpty()) return;
                once(token, () -> {
                    screen.close();
                    game.playSurpriseOpponentPiece(choice.effectId(), piece.orElseThrow());
                }).run();
            });
        }
    }

    @Override public void opponentMoveCancelled(PendingSquareEffect effect, int roll) {
        if (!current(effect.id())) return;
        long token = present(effect.id());
        screen.cancelled(game.prepareSurpriseEffect(effect.id()), roll, once(token, () -> {
            screen.close();
            game.confirmSurpriseEffect(effect.id());
        }));
    }

    @Override public void questionRequired(long id, Player player, Piece piece, Question question) {
        if (!current(id)) return;
        long token = present(id);
        screen.question(player, question, number -> {
            if (number < 1 || number > question.answers().size()) return;
            once(token, () -> {
                boolean correct = game.checkQuestionAnswer(id, number - 1);
                int steps = question.difficulty().steps();
                String next = "Move " + (correct ? "forward " : "backward ") + steps + " squares, subject to movement rules.";
                screen.feedback(correct, question.correctIndex() + 1, next, once(revision, () -> {
                    screen.close();
                    game.answerQuestion(id, number - 1);
                }));
            }).run();
        });
    }

    private boolean current(long id) {
        return !stopped && game.pendingSquareEffect().map(effect -> effect.id() == id).orElse(false);
    }

    private long present(long id) {
        activeId = id;
        revision++;
        lock.run();
        screen.close();
        return revision;
    }

    /** A callback belongs to one screen revision, not merely the whole landing request. */
    private Runnable once(long token, Runnable action) {
        return () -> {
            if (stopped || token != revision || game.pendingSquareEffect().map(e -> e.id() != activeId).orElse(true)) return;
            revision++;
            action.run();
        };
    }

    @Override public void turnPassed(Player next) { finished(); }
    @Override public void gameOver(List<Player> ranking) { finished(); }

    private void finished() {
        if (stopped || activeId == 0 || game.pendingSquareEffect().isPresent()) return;
        activeId = 0;
        revision++;
        screen.close();
        unlock.run();
    }

    /** Stops listening to the game and closes any open dialog; used when leaving the board. */
    public void stop() {
        if (stopped) return;
        stopped = true;
        revision++;
        game.removeListener(this);
        screen.close();
    }
}

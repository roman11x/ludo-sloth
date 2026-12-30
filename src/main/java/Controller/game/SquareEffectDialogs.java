package Controller.game;

import Controller.DisplayNames;
import Model.game.PendingOpponentMove;
import Model.game.PendingSurpriseEffect;
import Model.player.Player;
import Model.question.Question;
import View.game.QuestionView;
import View.game.SurpriseView;
import View.sound.SoundEffect;
import View.sound.SoundPlayer;
import javafx.scene.Parent;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;
import java.util.stream.Collectors;

/** Converts effect snapshots into View inputs. Views neither import Model nor evaluate rules. */
final class SquareEffectDialogs implements SquareEffectController.Screen {
    private final Parent owner;
    private final SurpriseView surprise = new SurpriseView();
    private final QuestionView question = new QuestionView();
    private final SoundPlayer sounds;

    /**
     * @param owner the board screen the dialogs open over
     * @param sounds plays a sound with each dialog
     */
    SquareEffectDialogs(Parent owner, SoundPlayer sounds) {
        this.owner = owner;
        this.sounds = sounds;
    }

    @Override public void surprise(PendingSurpriseEffect selected, Runnable next) {
        var effect = selected.effect();
        String player = effect.player().name();
        String color = DisplayNames.of(effect.piece().color());
        int piece = effect.piece().number();
        sounds.play(GameSounds.forSurprise(selected.event()));
        switch (selected.event()) {
            case MOVE_TO_FINISH -> surprise.showStraightToFinish(owner, player, color, piece, next);
            case RETURN_TO_CASTLE -> surprise.showBackToCastle(owner, player, color, piece, next);
            case MOVE_BACK_THREE -> surprise.showBackThreeSquares(owner, player, color, piece, selected.backwardSteps(), next);
            case SKIP_NEXT_TURN -> surprise.showLoseNextTurn(owner, player, next);
            case EXTRA_ULTRA_TURN -> surprise.showExtraTurnWithUltraBoost(owner, player, next);
            case MOVE_OPPONENT_BACKWARD -> throw new IllegalStateException("Opponent input has separate stages");
        }
    }

    @Override public void opponents(PendingSurpriseEffect effect, PendingOpponentMove choice,
                                    List<Player> offered, IntConsumer onChoose) {
        // The choice is offered again, with the same roll, if that opponent has no piece to move
        if (choice.roll() == 0) sounds.play(GameSounds.forSurprise(effect.event()));
        surprise.showOpponentSelection(owner, effect.effect().player().name(),
                offered.stream().map(Player::name).toList(),
                offered.stream().map(p -> DisplayNames.of(p.color())).toList(), choice.roll(), onChoose);
    }

    @Override public void pieces(PendingSurpriseEffect effect, PendingOpponentMove choice, IntConsumer onChoose) {
        Map<Integer, Integer> steps = choice.moves().stream().collect(Collectors.toMap(
                move -> move.piece().number(), move -> move.path().size()));
        surprise.showOpponentPieces(owner, effect.effect().player().name(), choice.selectedOpponent().name(),
                DisplayNames.of(choice.selectedOpponent().color()), choice.roll(), steps, onChoose);
    }

    @Override public void cancelled(PendingSurpriseEffect effect, int roll, Runnable onContinue) {
        sounds.play(SoundEffect.NO_MOVE);
        surprise.showOpponentCancellation(owner, effect.effect().player().name(), roll, onContinue);
    }

    @Override public void question(Player player, Question value, IntConsumer onAnswer) {
        sounds.play(SoundEffect.QUESTION);
        question.setOnAnswerChosen(onAnswer);
        question.show(owner, player.name(), levelWord(value), value.text(), value.answers());
    }

    @Override public void feedback(boolean correct, int correctNumber, String nextStep, Runnable onContinue) {
        sounds.play(correct ? SoundEffect.RIGHT_ANSWER : SoundEffect.WRONG_ANSWER);
        question.setOnContinue(onContinue);
        question.showFeedback(correct, correctNumber, nextStep);
    }

    /** The question's level as the board names it: "Easy", "Medium" or "Hard". */
    static String levelWord(Question question) {
        return BoardSquares.levelWord(question.difficulty());
    }

    @Override public void close() {
        surprise.close();
        question.close();
    }
}

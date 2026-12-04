package Model.game;

import Model.board.SquareType;

import java.util.Objects;

/** One cached selection for one landing; backwardSteps is a preview computed by the existing rules. */
public record PendingSurpriseEffect(PendingSquareEffect effect, SurpriseEvent event, int backwardSteps) {
    public PendingSurpriseEffect {
        Objects.requireNonNull(effect, "effect");
        Objects.requireNonNull(event, "event");
        if (effect.square().type() != SquareType.SURPRISE || backwardSteps < 0 || backwardSteps > 3) {
            throw new IllegalArgumentException("Invalid pending Surprise");
        }
    }
}

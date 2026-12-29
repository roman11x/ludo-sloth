package View.material;

import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.css.PseudoClass;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.Region;
import javafx.scene.transform.Scale;
import javafx.util.Duration;

/**
 * Material's outlined text field: its label rests inside the empty field and moves up onto the
 * outline while the field is used or filled. The field inside is an ordinary JavaFX one, so typing,
 * selecting, copying and screen readers work as they always do.
 */
public final class FloatingField extends Region {

    // States of the label, not of this node: with style rules for an ancestor's state, JavaFX 21
    // leaves the typed text of the field black until its next style change
    private static final PseudoClass RAISED = PseudoClass.getPseudoClass("raised");
    private static final PseudoClass ACTIVE = PseudoClass.getPseudoClass("active");
    private static final Duration DURATION = Duration.millis(150);
    // The label's size on the outline, compared with its size inside the field: 12px and 16px
    private static final double RAISED_SCALE = 0.75;
    /** Room above the outline for the upper half of the raised label. */
    public static final double OVERHANG = 8;
    // So the label's text starts where the typed text does; the label has 4px of padding
    private static final double LABEL_LEFT = 11;
    private static final double TEXT_AREA_LABEL_TOP = 13;

    private final TextInputControl input;
    private final Label label;
    private final Scale scale = new Scale(1, 1, 0, 0);
    // 0 while the label rests inside the field, 1 when it is on the outline
    private final DoubleProperty raised = new SimpleDoubleProperty(this, "raised");
    private Timeline moving;
    private boolean up;

    /**
     * @param labelText what the field is for, such as "Password"
     * @param input     the field itself; it gets the application's look
     */
    public FloatingField(String labelText, TextInputControl input) {
        this.input = input;
        input.getStyleClass().add("ludo-text-field");
        label = new Label(labelText);
        label.getStyleClass().add("floating-label");
        label.setLabelFor(input);
        // A click on the label reaches the field under it
        label.setMouseTransparent(true);
        label.getTransforms().add(scale);
        getChildren().addAll(input, label);

        raised.addListener(obs -> requestLayout());
        input.focusedProperty().addListener((obs, was, focused) -> {
            label.pseudoClassStateChanged(ACTIVE, focused);
            update();
        });
        input.textProperty().addListener(obs -> update());
        update();
    }

    private void update() {
        boolean shouldBeUp = input.isFocused() || !input.getText().isEmpty();
        if (shouldBeUp == up) {
            // Typing must not start the movement again
            return;
        }
        up = shouldBeUp;
        label.pseudoClassStateChanged(RAISED, up);
        double target = up ? 1 : 0;
        if (moving != null) {
            moving.stop();
            moving = null;
        }
        if (getScene() == null) {
            raised.set(target);
            return;
        }
        moving = new Timeline(new KeyFrame(DURATION, new KeyValue(raised, target, Interpolator.EASE_BOTH)));
        moving.play();
    }

    @Override
    protected void layoutChildren() {
        input.resizeRelocate(0, OVERHANG, getWidth(), getHeight() - OVERHANG);
        double height = label.prefHeight(-1);
        double inside = input instanceof TextArea ? OVERHANG + TEXT_AREA_LABEL_TOP
                : OVERHANG + (getHeight() - OVERHANG - height) / 2;
        double onOutline = OVERHANG - height * RAISED_SCALE / 2;
        double part = raised.get();
        scale.setX(1 - (1 - RAISED_SCALE) * part);
        scale.setY(scale.getX());
        label.resizeRelocate(LABEL_LEFT, snapPositionY(inside + (onOutline - inside) * part),
                Math.min(label.prefWidth(-1), Math.max(0, getWidth() - 2 * LABEL_LEFT)), height);
    }

    @Override
    protected double computeMinWidth(double height) {
        return input.minWidth(-1);
    }

    @Override
    protected double computePrefWidth(double height) {
        return input.prefWidth(-1);
    }

    @Override
    protected double computeMinHeight(double width) {
        return computePrefHeight(width);
    }

    @Override
    protected double computePrefHeight(double width) {
        return OVERHANG + input.prefHeight(width);
    }
}

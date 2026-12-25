package View.material;

import java.util.List;
import java.util.function.Function;

import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.scene.control.RadioButton;
import javafx.scene.control.Skin;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.skin.ToggleButtonSkin;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;

/**
 * Material's connected button group: a row of joined buttons of which one is chosen, for a few short
 * options. The chosen button is a full pill; the others are joined by small corners.
 * <p>
 * The buttons are radio buttons underneath, so the keyboard and screen readers treat them as such,
 * and choosing one again never leaves the group without a choice.
 *
 * @param <T> the type of the values to choose from
 */
public final class ConnectedButtonGroup<T> extends HBox {

    private static final double OUTER_CORNER = 20;
    private static final double INNER_CORNER = 8;
    private static final double PRESSED_CORNER = 4;
    private static final double BUTTON_GAP = 2;

    private final ToggleGroup toggles = new ToggleGroup();
    private final ReadOnlyObjectWrapper<T> value = new ReadOnlyObjectWrapper<>(this, "value");

    /**
     * Builds the group with nothing chosen yet.
     *
     * @param values the options, in order
     * @param text   the text on an option's button
     */
    public ConnectedButtonGroup(List<T> values, Function<T, String> text) {
        super(BUTTON_GAP);
        getStyleClass().add("connected-buttons");
        for (int i = 0; i < values.size(); i++) {
            Option option = new Option(text.apply(values.get(i)), i == 0, i == values.size() - 1);
            option.setUserData(values.get(i));
            option.setToggleGroup(toggles);
            getChildren().add(option);
        }
        toggles.selectedToggleProperty().addListener((obs, old, selected) -> value.set(valueOf(selected)));
    }

    @SuppressWarnings("unchecked")
    private T valueOf(Toggle toggle) {
        return toggle == null ? null : (T) toggle.getUserData();
    }

    /** The chosen value, or {@code null} while nothing is chosen. */
    public T getValue() {
        return value.get();
    }

    /** Changes whenever another value is chosen. */
    public ReadOnlyObjectProperty<T> valueProperty() {
        return value.getReadOnlyProperty();
    }

    /** Chooses {@code newValue}, or clears the choice when it is {@code null} or not an option. */
    public void setValue(T newValue) {
        toggles.selectToggle(toggles.getToggles().stream()
                .filter(toggle -> toggle.getUserData().equals(newValue))
                .findFirst().orElse(null));
    }

    /** One button of the group. */
    private static final class Option extends RadioButton {

        private final boolean first;
        private final boolean last;
        private double[] corners;

        private Option(String text, boolean first, boolean last) {
            super(text);
            this.first = first;
            this.last = last;
            getStyleClass().add("connected-button");
            if (first) {
                getStyleClass().add("connected-button-first");
            }
            if (last) {
                getStyleClass().add("connected-button-last");
            }
            setMinSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
            corners = cornersNow();
            CornerMotion motion = new CornerMotion(this);
            armedProperty().addListener(obs -> reshape(motion));
            selectedProperty().addListener(obs -> reshape(motion));
        }

        private void reshape(CornerMotion motion) {
            double[] from = corners;
            corners = cornersNow();
            motion.move(from, corners, false);
        }

        /** The corners the stylesheet gives this button in its present state. */
        private double[] cornersNow() {
            if (isSelected()) {
                return CornerMotion.same(OUTER_CORNER);
            }
            double inner = isArmed() ? PRESSED_CORNER : INNER_CORNER;
            double left = first ? OUTER_CORNER : inner;
            double right = last ? OUTER_CORNER : inner;
            return new double[]{left, right, right, left};
        }

        /** Drawn as a plain button, without the radio button's circle. */
        @Override
        protected Skin<?> createDefaultSkin() {
            return new ToggleButtonSkin(this);
        }
    }
}

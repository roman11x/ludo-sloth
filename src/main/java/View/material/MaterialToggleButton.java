package View.material;

import javafx.scene.control.ToggleButton;

/** A toggle with the same Material styling and press animation as ordinary application buttons. */
public final class MaterialToggleButton extends ToggleButton {
    /** Builds an accessible toggle, with optional shared application style classes. */
    public MaterialToggleButton(String text, String... styleClasses) {
        super(text);
        getStyleClass().add("ludo-button");
        getStyleClass().addAll(styleClasses);
        CornerMotion.tightenOnPress(this);
    }
}

package View.material;

import javafx.scene.Node;
import javafx.scene.control.Button;

/** A button in the application's look, whose corners tighten smoothly while it is pressed. */
public class MaterialButton extends Button {

    /**
     * @param text         the button's text
     * @param styleClasses which kind of button it is, such as {@code ludo-button-primary}; none is a
     *                     small outlined one
     */
    public MaterialButton(String text, String... styleClasses) {
        this(text, null, styleClasses);
    }

    /** Like {@link #MaterialButton(String, String...)}, with {@code graphic} before the text. */
    public MaterialButton(String text, Node graphic, String... styleClasses) {
        super(text, graphic);
        getStyleClass().add("ludo-button");
        getStyleClass().addAll(styleClasses);
        CornerMotion.tightenOnPress(this);
    }
}

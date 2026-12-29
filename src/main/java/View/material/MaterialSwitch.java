package View.material;

import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Circle;
import javafx.util.Duration;

/**
 * Material's switch, for a setting that is on or off and applies at once. A toggle button
 * underneath, so Space works; screen readers are told it is a check box.
 */
public final class MaterialSwitch extends ToggleButton {

    private static final Duration DURATION = Duration.millis(150);
    private static final double TRACK_WIDTH = 52;
    private static final double TRACK_HEIGHT = 32;
    private static final double OFF_RADIUS = 8;
    private static final double ON_RADIUS = 12;
    private static final double PRESSED_RADIUS = 14;

    private final Circle thumb = new Circle(OFF_RADIUS);
    private Timeline moving;

    /** @param accessibleText what the switch turns on, for screen readers */
    public MaterialSwitch(String accessibleText) {
        setAccessibleRole(AccessibleRole.CHECK_BOX);
        setAccessibleText(accessibleText);
        getStyleClass().setAll("material-switch");
        thumb.getStyleClass().add("material-switch-thumb");
        StackPane track = new StackPane(thumb);
        track.getStyleClass().add("material-switch-track");
        track.setMinSize(TRACK_WIDTH, TRACK_HEIGHT);
        track.setMaxSize(TRACK_WIDTH, TRACK_HEIGHT);
        track.setAlignment(Pos.CENTER);
        setGraphic(track);
        setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        setMinSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        thumb.setTranslateX(place());
        selectedProperty().addListener(obs -> move());
        armedProperty().addListener(obs -> move());
    }

    /** The thumb's distance from the middle: it stays centred in the round end of the track. */
    private double place() {
        double fromMiddle = (TRACK_WIDTH - TRACK_HEIGHT) / 2;
        return isSelected() ? fromMiddle : -fromMiddle;
    }

    private void move() {
        double radius = isArmed() ? PRESSED_RADIUS : isSelected() ? ON_RADIUS : OFF_RADIUS;
        if (moving != null) {
            moving.stop();
        }
        if (getScene() == null) {
            thumb.setTranslateX(place());
            thumb.setRadius(radius);
            return;
        }
        moving = new Timeline(new KeyFrame(DURATION,
                new KeyValue(thumb.translateXProperty(), place(), Interpolator.EASE_BOTH),
                new KeyValue(thumb.radiusProperty(), radius, Interpolator.EASE_BOTH)));
        moving.play();
    }
}

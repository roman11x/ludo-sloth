package View.material;

import java.util.Locale;

import javafx.animation.Interpolator;
import javafx.animation.Transition;
import javafx.scene.control.ButtonBase;
import javafx.scene.layout.Region;
import javafx.util.Duration;

/**
 * Animates a control's corners between two shapes of the stylesheet, which JavaFX's own styles would
 * change at once. The stylesheet stays in charge: this class only sets the corners while they move.
 */
final class CornerMotion {

    private static final Duration DURATION = Duration.millis(150);
    // From this height on, a pressed button keeps slightly rounder corners; as in ludo.css
    private static final double LARGE_BUTTON_HEIGHT = 56;
    private static final double PRESSED_CORNER = 8;
    private static final double LARGE_PRESSED_CORNER = 12;

    private final Region region;
    private double[] shown;
    private Transition running;

    CornerMotion(Region region) {
        this.region = region;
    }

    /** Makes a fully rounded button tighten its corners while it is pressed. */
    static void tightenOnPress(ButtonBase button) {
        CornerMotion motion = new CornerMotion(button);
        button.armedProperty().addListener((obs, was, armed) -> {
            double[] round = same(Math.min(button.getWidth(), button.getHeight()) / 2);
            double[] pressed = same(button.getHeight() < LARGE_BUTTON_HEIGHT ? PRESSED_CORNER : LARGE_PRESSED_CORNER);
            motion.move(armed ? round : pressed, armed ? pressed : round);
        });
    }

    /**
     * Moves to {@code to}, from the corners on screen if they are still moving and otherwise from
     * {@code from}. Both are top-left, top-right, bottom-right, bottom-left, in pixels, and
     * {@code to} is what the stylesheet gives the control's new state.
     */
    void move(double[] from, double[] to) {
        double[] start = running == null ? from : shown;
        if (running != null) {
            running.stop();
        }
        if (region.getScene() == null) {
            finish();
            return;
        }
        running = new Transition() {
            {
                setCycleDuration(DURATION);
                setInterpolator(Interpolator.EASE_OUT);
            }

            @Override
            protected void interpolate(double fraction) {
                show(between(start, to, fraction));
            }
        };
        running.setOnFinished(event -> finish());
        show(start);
        running.play();
    }

    private void show(double[] corners) {
        shown = corners;
        String radii = String.format(Locale.ROOT, "%.1f %.1f %.1f %.1f",
                corners[0], corners[1], corners[2], corners[3]);
        region.setStyle("-fx-background-radius: " + radii + "; -fx-border-radius: " + radii + ";");
    }

    private void finish() {
        running = null;
        region.setStyle("");
    }

    static double[] same(double corner) {
        return new double[]{corner, corner, corner, corner};
    }

    static double[] between(double[] from, double[] to, double fraction) {
        double[] corners = new double[from.length];
        for (int i = 0; i < corners.length; i++) {
            corners[i] = from[i] + (to[i] - from[i]) * fraction;
        }
        return corners;
    }
}

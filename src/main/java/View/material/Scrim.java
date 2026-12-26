package View.material;

import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableBooleanValue;
import javafx.beans.value.ObservableValue;
import javafx.scene.Parent;
import javafx.scene.effect.ColorAdjust;
import javafx.stage.Window;
import javafx.util.Duration;

/**
 * Darkens a window while another one is open over it, as Material does, so the open one stands out.
 * It fades, so that it does not flicker when one window follows another.
 */
final class Scrim {

    // Material's scrim: black at 32%
    private static final double DARKNESS = -0.32;
    private static final Duration FADE = Duration.millis(200);
    private static final String KEY = Scrim.class.getName();

    private final Parent screen;
    private final ColorAdjust shade = new ColorAdjust();
    private Timeline fading;
    private int windowsOver;

    private Scrim(Parent screen) {
        this.screen = screen;
    }

    /** Darkens what {@code owner} shows for as long as {@code open} is true. */
    static void darken(Window owner, ObservableBooleanValue open) {
        open.addListener(new ChangeListener<>() {
            // The screen the window opened over; the owner may show another one by the time it closes
            private Scrim scrim;

            @Override
            public void changed(ObservableValue<? extends Boolean> value, Boolean was, Boolean isOpen) {
                if (isOpen) {
                    scrim = of(owner.getScene().getRoot());
                    scrim.change(1);
                } else if (scrim != null) {
                    scrim.change(-1);
                }
            }
        });
    }

    /** A screen has one scrim, however many windows are open over it. */
    private static Scrim of(Parent screen) {
        return (Scrim) screen.getProperties().computeIfAbsent(KEY, key -> new Scrim(screen));
    }

    private void change(int windows) {
        windowsOver += windows;
        if (fading != null) {
            fading.stop();
        }
        screen.setEffect(shade);
        fading = new Timeline(new KeyFrame(FADE,
                new KeyValue(shade.brightnessProperty(), windowsOver > 0 ? DARKNESS : 0)));
        fading.setOnFinished(event -> {
            if (windowsOver == 0) {
                screen.setEffect(null);
            }
        });
        fading.play();
    }
}

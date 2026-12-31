package View.game;

import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.util.Duration;

/** Master Sloth with a gift for the surprise window. The lid jumps onto his head, and he sleeps on. */
final class SlothGift extends ImageView {

    private static final double HEIGHT = 140;
    private static final Image CLOSED = picture("gift_closed");
    private static final Image OPEN = picture("gift_open");

    private final Timeline opening = new Timeline(
            new KeyFrame(Duration.millis(450), new KeyValue(scaleYProperty(), 1)),
            new KeyFrame(Duration.millis(550), event -> setImage(OPEN),
                    new KeyValue(scaleYProperty(), 0.94, Interpolator.EASE_IN),
                    new KeyValue(translateYProperty(), 0), new KeyValue(rotateProperty(), 0)),
            new KeyFrame(Duration.millis(660), new KeyValue(scaleYProperty(), 1, Interpolator.EASE_OUT),
                    new KeyValue(translateYProperty(), -8, Interpolator.EASE_OUT),
                    new KeyValue(rotateProperty(), -4, Interpolator.EASE_OUT)),
            new KeyFrame(Duration.millis(830), new KeyValue(translateYProperty(), 0, Interpolator.EASE_BOTH),
                    new KeyValue(rotateProperty(), 0, Interpolator.EASE_BOTH)));

    SlothGift() {
        getStyleClass().add("sloth-gift");
        setPreserveRatio(true);
        setFitHeight(HEIGHT);
    }

    void open() {
        setImage(CLOSED);
        opening.playFromStart();
    }

    private static Image picture(String name) {
        return new Image(SlothGift.class.getResource("/sloth/" + name + ".png").toExternalForm());
    }
}

package View.game;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Region;
import javafx.scene.transform.Scale;
import javafx.util.Duration;

/**
 * Master Sloth, who sleeps standing beside the board. He kicks captured pieces home without waking
 * up, bows to the winner, and shares a fact when he is clicked.
 */
final class SlothView extends Region {

    /**
     * His pictures, such as {@code sloth/one_eye.png}, with his feet in the same place. The two of the
     * kick are wider, and half the size so that they stay smooth on a small board.
     */
    private enum Pose {
        ASLEEP, ONE_EYE, JUMP, KICK, BOW_1, BOW_2, BOW_3, BOW_4, BOW_5;

        private final Image image = new Image(SlothView.class.getResource(
                "/sloth/" + name().toLowerCase(Locale.ROOT) + ".png").toExternalForm());
    }

    /** From the start of a kick until his foot hits the piece. */
    static final Duration KICK_ARRIVAL = Duration.millis(90);

    // The kick, as parts of the board and of the picture. His foot is the point that hits the piece
    private static final double KICK_HEIGHT = 0.3;
    static final double FOOT_X = 0.15;
    static final double FOOT_Y = 0.69;
    private static final double RUN_UP = 0.3;
    private static final double MIN_BUBBLE_WIDTH = 180;

    private final ImageView master = new ImageView();
    private final Button figure = new Button(null, master);
    private final Label bubble = new Label();
    private final ImageView kicker = new ImageView();

    private final Timeline sleeping = new Timeline(
            pose(master, Pose.ASLEEP, 0), pose(master, Pose.ONE_EYE, 13_000), pose(master, Pose.ASLEEP, 14_500));
    private final Timeline bowing = new Timeline();
    private final PauseTransition speaking = new PauseTransition(Duration.seconds(12));
    private final Timeline kicking = new Timeline();

    SlothView() {
        master.setPreserveRatio(true);
        master.fitWidthProperty().bind(widthProperty());
        master.fitHeightProperty().bind(heightProperty());
        Scale chest = new Scale();
        chest.pivotYProperty().bind(heightProperty());
        master.getTransforms().add(chest);
        figure.getStyleClass().setAll("sloth");
        figure.setAccessibleText("Ask Master Sloth");
        figure.setTooltip(new Tooltip("Ask Master Sloth"));
        bubble.getStyleClass().add("sloth-bubble");
        bubble.setWrapText(true);
        bubble.setVisible(false);
        bubble.setOnMouseClicked(event -> closeBubble());
        getChildren().addAll(figure, bubble);

        kicker.getStyleClass().add("sloth-kick");
        kicker.setPreserveRatio(true);
        kicker.setManaged(false);
        kicker.setMouseTransparent(true);
        kicker.setVisible(false);

        Timeline breathing = new Timeline(new KeyFrame(Duration.seconds(2),
                new KeyValue(chest.yProperty(), 1.03, Interpolator.EASE_BOTH)));
        breathing.setAutoReverse(true);
        breathing.setCycleCount(Animation.INDEFINITE);
        sleeping.setCycleCount(Animation.INDEFINITE);
        speaking.setOnFinished(event -> closeBubble());
        for (Pose pose : EnumSet.range(Pose.BOW_1, Pose.BOW_5)) {
            bowing.getKeyFrames().add(pose(master, pose, 130 * (pose.ordinal() - Pose.BOW_1.ordinal())));
        }
        bowing.getKeyFrames().add(new KeyFrame(Duration.millis(1000)));
        bowing.setAutoReverse(true);
        bowing.setCycleCount(2);
        bowing.setOnFinished(event -> sleeping.playFromStart());
        kicking.setOnFinished(event -> {
            kicker.setVisible(false);
            figure.setVisible(true);
        });
        sceneProperty().addListener((obs, old, scene) -> {
            if (scene == null) {
                // A running animation would keep the whole screen in memory
                List.of(breathing, sleeping, bowing, speaking, kicking).forEach(Animation::stop);
            } else {
                breathing.play();
                sleeping.play();
            }
        });
    }

    /** The picture of his kick, to be laid over the board. */
    Node kicker() {
        return kicker;
    }

    void setFacts(Supplier<String> facts) {
        figure.setOnAction(event -> {
            bubble.setText(facts.get());
            bubble.setVisible(true);
            sleeping.stop();
            master.setImage(Pose.ONE_EYE.image);
            speaking.playFromStart();
        });
    }

    /** Goes back to sleep if he was saying a fact. */
    void closeBubble() {
        if (bubble.isVisible()) {
            speaking.stop();
            bubble.setVisible(false);
            sleeping.playFromStart();
        }
    }

    /** Appears on the board and kicks the piece at this point, from the side with more room. */
    void kick(double x, double y, double boardSize) {
        double height = boardSize * KICK_HEIGHT;
        double width = height * Pose.KICK.image.getWidth() / Pose.KICK.image.getHeight();
        boolean fromLeft = x > boardSize / 2;
        kicker.setFitHeight(height);
        kicker.setScaleX(fromLeft ? -1 : 1);
        kicker.relocate(x - width * (fromLeft ? 1 - FOOT_X : FOOT_X), y - height * FOOT_Y);
        double away = width * (fromLeft ? -RUN_UP : RUN_UP);

        kicking.stop();
        kicking.getKeyFrames().setAll(
                pose(kicker, Pose.KICK, 0, new KeyValue(kicker.translateXProperty(), away),
                        new KeyValue(kicker.opacityProperty(), 1)),
                new KeyFrame(KICK_ARRIVAL, new KeyValue(kicker.translateXProperty(), 0, Interpolator.EASE_OUT)),
                pose(kicker, Pose.JUMP, 420, new KeyValue(kicker.translateXProperty(), 0),
                        new KeyValue(kicker.opacityProperty(), 1)),
                new KeyFrame(Duration.millis(600), new KeyValue(kicker.translateXProperty(), away, Interpolator.EASE_IN),
                        new KeyValue(kicker.opacityProperty(), 0)));
        figure.setVisible(false);
        kicker.setVisible(true);
        kicking.play();
    }

    void pauseKick() {
        kicking.pause();
    }

    void resumeKick() {
        if (kicking.getStatus() == Animation.Status.PAUSED) {
            kicking.play();
        }
    }

    /** Bows to the winner. He has nothing more to say in this game. */
    void bow() {
        speaking.stop();
        bubble.setVisible(false);
        sleeping.stop();
        figure.setOnAction(null);
        bowing.playFromStart();
    }

    private static KeyFrame pose(ImageView view, Pose pose, double millis, KeyValue... values) {
        return new KeyFrame(Duration.millis(millis), event -> view.setImage(pose.image), values);
    }

    @Override
    protected void layoutChildren() {
        figure.resizeRelocate(0, 0, getWidth(), getHeight());
        double bubbleWidth = Math.max(MIN_BUBBLE_WIDTH, getWidth());
        double bubbleHeight = bubble.prefHeight(bubbleWidth);
        bubble.resizeRelocate(getWidth() - bubbleWidth, -bubbleHeight, bubbleWidth, bubbleHeight);
    }
}

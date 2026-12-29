package View.menu;

import View.material.MaterialShapes;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.layout.Pane;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Path;
import javafx.scene.shape.Rectangle;

/**
 * The Main Menu's decoration: a large cookie with four dots, like a Castle with its four pieces,
 * and a flower and a clover at the edges. It follows the window's size and never takes clicks,
 * keyboard focus or a screen reader's attention.
 */
final class MenuArtwork extends Pane {

    /** The narrowest menu that has room for the cookie beside the buttons. */
    static final double WIDE_LAYOUT_WIDTH = 760;

    private static final double UNIT = 100; // shapes are built at this diameter and scaled
    private static final double CORNER_RADIUS = 28;

    private final Group cookie;
    private final Path flower = MaterialShapes.flower(UNIT);
    private final Path clover = MaterialShapes.clover(UNIT);

    MenuArtwork() {
        Path body = MaterialShapes.cookie(12, UNIT);
        body.getStyleClass().add("menu-cookie");
        cookie = new Group(body, dot(-1, -1), dot(1, -1), dot(-1, 1), dot(1, 1));
        cookie.setRotate(-9);
        flower.getStyleClass().add("menu-flower");
        clover.getStyleClass().add("menu-clover");
        getChildren().addAll(flower, clover, cookie);
        setMouseTransparent(true);

        // Shapes that reach over the edge are cut off at the card's rounded corners
        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(widthProperty());
        clip.heightProperty().bind(heightProperty());
        clip.setArcWidth(2 * CORNER_RADIUS);
        clip.setArcHeight(2 * CORNER_RADIUS);
        setClip(clip);
    }

    @Override
    protected void layoutChildren() {
        double width = getWidth();
        double height = getHeight();
        boolean wide = width >= WIDE_LAYOUT_WIDTH;
        cookie.setVisible(wide);
        if (wide) {
            double size = Math.min(height * 0.66, width * 0.40);
            place(cookie, width * 0.72, height * 0.5, size);
            place(flower, width * 0.97, height * 0.10, size * 0.62);
            place(clover, width * 0.51, height * 0.96, size * 0.46);
        } else {
            place(flower, width, 0, width * 0.34);
            place(clover, 0, height, width * 0.30);
        }
    }

    private static void place(Node shape, double centreX, double centreY, double diameter) {
        shape.setScaleX(diameter / UNIT);
        shape.setScaleY(diameter / UNIT);
        shape.setLayoutX(centreX);
        shape.setLayoutY(centreY);
    }

    private static Circle dot(int column, int row) {
        Circle dot = new Circle(column * UNIT * 0.15, row * UNIT * 0.15, UNIT * 0.095);
        dot.getStyleClass().add("menu-cookie-dot");
        return dot;
    }
}

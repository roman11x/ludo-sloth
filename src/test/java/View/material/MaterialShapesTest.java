package View.material;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javafx.geometry.Bounds;
import javafx.scene.paint.Color;
import javafx.scene.shape.ArcTo;
import javafx.scene.shape.ClosePath;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Path;

/** Checks the size, position and roundness of the decorative shapes. No window is opened. */
class MaterialShapesTest {

    private static final double DIAMETER = 100;

    private static final List<Path> SHAPES = List.of(MaterialShapes.cookie(12, DIAMETER),
            MaterialShapes.cookie(9, DIAMETER), MaterialShapes.clover(DIAMETER), MaterialShapes.flower(DIAMETER));

    @BeforeAll
    static void fillShapes() {
        // A path without a fill or an outline has no bounds; in the app the stylesheet fills it
        SHAPES.forEach(shape -> shape.setFill(Color.BLACK));
    }

    @Test
    void shapesAreClosed() {
        for (Path shape : SHAPES) {
            assertTrue(shape.getElements().getFirst() instanceof MoveTo);
            assertTrue(shape.getElements().getLast() instanceof ClosePath);
        }
    }

    @Test
    void shapesFillTheirDiameterAroundTheCentre() {
        for (Path shape : SHAPES) {
            Bounds bounds = shape.getBoundsInLocal();
            assertEquals(0, bounds.getCenterX(), 2);
            assertEquals(0, bounds.getCenterY(), 2);
            // The clover's leaves point to the corners, so its full size shows when it is turned
            double upright = Math.max(bounds.getWidth(), bounds.getHeight());
            assertEquals(DIAMETER, Math.max(upright, turnedWidth(shape)), 4);
        }
    }

    @Test
    void cookieHasOneRoundedTopAndOneRoundedDipPerWave() {
        assertEquals(24, arcs(MaterialShapes.cookie(12, DIAMETER)));
        assertEquals(18, arcs(MaterialShapes.cookie(9, DIAMETER)));
    }

    @Test
    void sizeFollowsTheDiameter() {
        Path small = MaterialShapes.flower(DIAMETER);
        Path large = MaterialShapes.flower(3 * DIAMETER);
        small.setFill(Color.BLACK);
        large.setFill(Color.BLACK);
        assertEquals(3 * small.getBoundsInLocal().getWidth(), large.getBoundsInLocal().getWidth(), 0.5);
    }

    private static double turnedWidth(Path shape) {
        shape.setRotate(45);
        double width = shape.getBoundsInParent().getWidth();
        shape.setRotate(0);
        return width;
    }

    private static long arcs(Path shape) {
        return shape.getElements().stream().filter(ArcTo.class::isInstance).count();
    }
}

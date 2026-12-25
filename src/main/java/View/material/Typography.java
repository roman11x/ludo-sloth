package View.material;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

import javafx.scene.text.Font;

/**
 * The application's typeface, Inter, in three weights: Regular for running text and Medium for headings
 * and labels, as in the Material type scale, and Bold for the texts on the board. The sizes are in
 * {@code ludo.css}, one rule per type role.
 */
public final class Typography {

    /** The family JavaFX gives the Medium file: a family of its own, not a weight of Inter. */
    private static final String MEDIUM_FAMILY = "Inter Medium";
    private static final String REGULAR_FAMILY = "Inter";
    private static final double TABLE_TEXT_SIZE = 14;

    static {
        loadFont("Inter-Regular.ttf");
        loadFont("Inter-Medium.ttf");
        loadFont("Inter-Bold.ttf");
    }

    private Typography() {
    }

    /** Makes Inter available to the stylesheets. Call it before the first screen is shown. */
    public static void load() {
        // The fonts are loaded once, when this class is first used
    }

    /** Returns the font of a table's column headers, for measuring how wide a header is. */
    public static Font tableHeader() {
        return Font.font(MEDIUM_FAMILY, TABLE_TEXT_SIZE);
    }

    /** Returns the font of a table's cells, for measuring how tall wrapped text is. */
    public static Font tableCell() {
        return Font.font(REGULAR_FAMILY, TABLE_TEXT_SIZE);
    }

    private static void loadFont(String fileName) {
        try (InputStream file = Typography.class.getResourceAsStream("/fonts/" + fileName)) {
            // The size only applies to the returned Font; the stylesheets choose their own
            if (file == null || Font.loadFont(file, TABLE_TEXT_SIZE) == null) {
                throw new IllegalStateException("The font " + fileName + " is missing or cannot be read");
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}

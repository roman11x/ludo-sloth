package View.theme;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import javafx.scene.Scene;

/**
 * Writes a theme's colours as a small stylesheet that replaces the application colours of
 * {@code ludo.css}. The players' and question levels' colours are not among them.
 */
public final class ThemeStylesheet {

    // The content colours that are also drawn, faintly, over the control the mouse is on
    private static final List<String> STATE_LAYERS = List.of("on-primary", "on-secondary-container", "on-surface");
    // Material's opacities, as the last two digits of a colour: 8%, 10% and 38%
    private static final String HOVER = "14";
    private static final String PRESSED = "1a";
    private static final String DISABLED_CONTAINER = "1a";
    private static final String DISABLED_CONTENT = "61";

    private ThemeStylesheet() {
    }

    /**
     * Shows {@code scene}, and every screen it shows later, in these colours.
     *
     * @param colours hex colours such as {@code #635690} by role name, such as {@code on-primary}
     */
    public static void apply(Scene scene, Map<String, String> colours) {
        String address = "data:text/css;base64,"
                + Base64.getEncoder().encodeToString(css(colours).getBytes(StandardCharsets.UTF_8));
        // Both in one step, so that the window is never drawn without a theme
        scene.getStylesheets().setAll(ThemeStylesheet.class.getResource("/View/ludo.css").toExternalForm(), address);
    }

    /** The stylesheet itself: one {@code .root} block that gives every application colour its value. */
    public static String css(Map<String, String> colours) {
        StringBuilder css = new StringBuilder(".root {\n");
        colours.forEach((role, colour) -> add(css, role.startsWith("board-") ? "" : "md-", role, colour));
        for (String content : STATE_LAYERS) {
            add(css, "app-hover-", content, colours.get(content) + HOVER);
            add(css, "app-pressed-", content, colours.get(content) + PRESSED);
        }
        add(css, "app-disabled-", "container", colours.get("on-surface") + DISABLED_CONTAINER);
        add(css, "app-disabled-", "content", colours.get("on-surface-variant") + DISABLED_CONTENT);
        return css.append("}\n").toString();
    }

    private static void add(StringBuilder css, String group, String name, String colour) {
        css.append("    -").append(group).append(name).append(": ").append(colour).append(";\n");
    }
}

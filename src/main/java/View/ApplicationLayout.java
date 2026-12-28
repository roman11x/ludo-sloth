package View;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.scene.control.ScrollPane;

import java.util.Objects;

/** Keeps application controls outside the replaceable screen, without recreating either one. */
public final class ApplicationLayout extends BorderPane {
    // Keep this first child stable: replacing BorderPane.center directly moves the screen after
    // the music bar in traversal order and steals the initial keyboard focus from the game/menu.
    private final ScrollPane screens = new ScrollPane(new Region());

    /** Creates a stable screen container with the supplied music controls below it. */
    public ApplicationLayout(Parent musicBar) {
        screens.setMinSize(0, 0);
        screens.setFitToWidth(true);
        screens.setFitToHeight(true);
        screens.setFocusTraversable(false);
        screens.getStyleClass().add("application-screens");
        setCenter(screens);
        setBottom(Objects.requireNonNull(musicBar, "musicBar"));
    }

    /** Replaces only the central screen and resets its scroll position. */
    public void showScreen(Parent screen) {
        Objects.requireNonNull(screen, "screen");
        if (currentScreen() != screen) {
            screens.setContent(screen);
            screens.setVvalue(screens.getVmin());
            screens.setHvalue(screens.getHmin());
        }
    }

    /** The original screen root still owns its close guard and all game state. */
    public Parent currentScreen() {
        return (Parent) screens.getContent();
    }

    /** Scene-wide game shortcuts must not intercept typing or button presses in the music bar. */
    public boolean containsInCurrentScreen(Object target) {
        if (!(target instanceof Node node)) return false;
        for (Node current = node; current != null; current = current.getParent()) {
            if (current == currentScreen()) return true;
        }
        return false;
    }
}

package View.material;

import javafx.application.ConditionalFeature;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.collections.ObservableList;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Path;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;

/**
 * Gives windows that open over the application Material's look: rounded corners, no title bar, the
 * application darkened behind them, and in alerts a badge instead of JavaFX's own icon. What the
 * windows ask and how they close does not change.
 */
public final class MaterialDialog {

    // Set where the system cannot draw transparent windows: rounded corners would show black there
    private static final PseudoClass SQUARE = PseudoClass.getPseudoClass("square");
    private static final int BADGE_WAVES = 9;
    private static final double BADGE_SIZE = 44;

    private MaterialDialog() {
    }

    /**
     * Prepares {@code alert} to be shown. Call it once its texts and buttons are set.
     *
     * @param owner the window it opens over, whose colours it takes; {@code null} before the
     *              application has a window
     */
    public static void prepare(Alert alert, Window owner) {
        DialogPane pane = alert.getDialogPane();
        if (owner == null) {
            pane.getStylesheets().add(MaterialDialog.class.getResource("/View/ludo.css").toExternalForm());
        } else {
            alert.initOwner(owner);
            Scrim.darken(owner, alert.showingProperty());
        }
        alert.initStyle(windowStyle());
        pane.getScene().setFill(Color.TRANSPARENT);
        markSquare(pane);
        alert.setGraphic(badge(switch (alert.getAlertType()) {
            case CONFIRMATION -> "?";
            case INFORMATION -> "i";
            default -> "!";
        }));
        for (ButtonType type : alert.getButtonTypes()) {
            if (pane.lookupButton(type) instanceof Button button) {
                CornerMotion.tightenOnPress(button);
            }
        }
    }

    /**
     * A window without a frame that opens over {@code owner}, which is darkened while it is open. Its
     * content's stylesheet rounds the corners.
     */
    public static Stage roundedStage(Window owner) {
        Stage stage = new Stage(windowStyle());
        stage.initOwner(owner);
        Scrim.darken(owner, stage.showingProperty());
        return stage;
    }

    /**
     * Gives a {@link #roundedStage(Window)} its scene. While the window is open it follows its owner's
     * colours, which change with the desktop wallpaper.
     */
    public static Scene roundedScene(Stage stage, Parent content) {
        markSquare(content);
        Scene scene = new Scene(content);
        scene.setFill(Color.TRANSPARENT);
        ObservableList<String> ownersStylesheets = stage.getOwner().getScene().getStylesheets();
        Bindings.bindContent(scene.getStylesheets(), ownersStylesheets);
        stage.showingProperty().addListener((obs, was, showing) -> {
            // The owner outlives the window, so it must not keep a listener for each one that was open
            if (!showing) {
                Bindings.unbindContent(scene.getStylesheets(), ownersStylesheets);
            }
        });
        stage.setScene(scene);
        return scene;
    }

    private static StageStyle windowStyle() {
        return canRound() ? StageStyle.TRANSPARENT : StageStyle.UNDECORATED;
    }

    private static void markSquare(Node content) {
        content.pseudoClassStateChanged(SQUARE, !canRound());
    }

    private static boolean canRound() {
        return Platform.isSupported(ConditionalFeature.TRANSPARENT_WINDOW);
    }

    private static Node badge(String mark) {
        Path cookie = MaterialShapes.cookie(BADGE_WAVES, BADGE_SIZE);
        cookie.getStyleClass().add("dialog-badge");
        Text text = new Text(mark);
        text.getStyleClass().add("dialog-badge-mark");
        return new StackPane(cookie, text);
    }
}

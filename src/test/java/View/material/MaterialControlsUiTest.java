package View.material;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.awt.Desktop;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import Model.theme.BuiltInPalette;
import View.theme.ThemeStylesheet;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TextField;
import javafx.scene.effect.ColorAdjust;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.text.Text;
import javafx.scene.transform.Scale;
import javafx.stage.Stage;

/** The Material controls in a real window (opt in with {@code -Dsloth.fx.tests=true}). */
@EnabledIfSystemProperty(named = "sloth.fx.tests", matches = "true")
class MaterialControlsUiTest {

    private static final long LONGER_THAN_THE_ANIMATIONS = 500;
    private static final long WAIT_SECONDS = 5;

    private final VBox content = new VBox(8);
    private Stage stage;

    @BeforeEach
    void openWindow() throws Exception {
        try {
            CompletableFuture<Void> ready = new CompletableFuture<>();
            Platform.startup(() -> {
                Platform.setImplicitExit(false);
                ready.complete(null);
            });
            ready.get(15, TimeUnit.SECONDS);
        } catch (IllegalStateException alreadyRunning) {
            // JavaFX was started by an earlier test in the same JVM
        }
        fx(() -> {
            Scene scene = new Scene(content, 400, 400);
            scene.getStylesheets().add(css("/View/ludo.css"));
            stage = new Stage();
            stage.setScene(scene);
            stage.show();
            return null;
        });
        activateTestApplication();
    }

    @AfterEach
    void closeWindow() throws Exception {
        fx(() -> {
            stage.close();
            return null;
        });
    }

    @Test
    void buttonGroupAlwaysKeepsAChoiceOnceOneIsMade() throws Exception {
        fx(() -> {
            ConnectedButtonGroup<Integer> group = new ConnectedButtonGroup<>(List.of(2, 3, 4), String::valueOf);
            List<Integer> heard = new ArrayList<>();
            group.valueProperty().addListener((obs, old, value) -> heard.add(value));
            content.getChildren().add(group);
            assertNull(group.getValue());
            button(group, 1).fire();
            assertEquals(3, group.getValue());
            button(group, 1).fire();
            assertEquals(3, group.getValue(), "choosing the same button again");
            button(group, 2).fire();
            assertEquals(List.of(3, 4), heard, "one change for each new choice, never null between them");
            group.setValue(null);
            assertNull(group.getValue(), "only the application can clear it");
            return null;
        });
    }

    @Test
    void arrowKeysMoveTheChoice() throws Exception {
        fx(() -> {
            ConnectedButtonGroup<String> group =
                    new ConnectedButtonGroup<>(List.of("Easy", "Medium", "Hard"), name -> name);
            group.setValue("Easy");
            content.getChildren().add(group);
            // The keys go by where the buttons are
            layOut();
            button(group, 0).requestFocus();
            pressKey(KeyCode.RIGHT);
            assertEquals("Medium", group.getValue());
            pressKey(KeyCode.LEFT);
            assertEquals("Easy", group.getValue());
            return null;
        });
    }

    @Test
    void groupCornersReturnToTheStylesheetAfterTheAnimation() throws Exception {
        ConnectedButtonGroup<Integer> group = fx(() -> {
            ConnectedButtonGroup<Integer> built = new ConnectedButtonGroup<>(List.of(2, 3, 4), String::valueOf);
            content.getChildren().add(built);
            layOut();
            button(built, 0).fire();
            assertFalse(button(built, 0).getStyle().isEmpty(), "the corners should be moving");
            return built;
        });
        Thread.sleep(LONGER_THAN_THE_ANIMATIONS);
        fx(() -> {
            layOut();
            assertEquals("", button(group, 0).getStyle());
            assertEquals(20, corner(button(group, 0)));
            assertEquals(8, corner(button(group, 1)));
            return null;
        });
    }

    @Test
    void pressedButtonsKeepTheirTightCornersUntilReleased() throws Exception {
        List<ButtonBase> buttons = new ArrayList<>();
        Alert alert = fx(() -> {
            MaterialButton large = new MaterialButton("Start", "ludo-button-primary");
            MaterialButton small = new MaterialButton("Save", "ludo-button-primary", "admin-action-button");
            content.getChildren().addAll(large, small);
            layOut();
            Alert built = new Alert(Alert.AlertType.CONFIRMATION, "Really?", ButtonType.YES, ButtonType.NO);
            MaterialDialog.prepare(built, stage);
            built.show();
            buttons.addAll(List.of(large, small, (ButtonBase) built.getDialogPane().lookupButton(ButtonType.YES)));
            buttons.forEach(ButtonBase::arm);
            return built;
        });
        Thread.sleep(LONGER_THAN_THE_ANIMATIONS);
        fx(() -> {
            assertEquals(List.of(12.0, 8.0, 8.0), corners(buttons), "still pressed");
            buttons.forEach(ButtonBase::disarm);
            return null;
        });
        Thread.sleep(LONGER_THAN_THE_ANIMATIONS);
        fx(() -> {
            for (ButtonBase button : buttons) {
                assertEquals("", button.getStyle(), "the stylesheet decides again");
                assertTrue(corner(button) >= button.getHeight() / 2, button.getText() + " should be round");
            }
            alert.close();
            return null;
        });
    }

    @Test
    void typingDoesNotDelayTheLabel() throws Exception {
        TextField field = new TextField();
        FloatingField floating = fx(() -> {
            FloatingField built = new FloatingField("Password", field);
            content.getChildren().addAll(new TextField(), built);
            layOut();
            field.requestFocus();
            return built;
        });
        // The movement takes 150 ms; without the fix each key would start it again
        for (int key = 0; key < 8; key++) {
            Thread.sleep(50);
            fx(() -> {
                field.appendText("x");
                return null;
            });
        }
        fx(() -> {
            layOut();
            Label label = (Label) floating.lookup(".floating-label");
            assertEquals(0.75, ((Scale) label.getTransforms().getFirst()).getX(), 0.001);
            return null;
        });
    }

    @Test
    void labelLeavesTheFieldWhileItIsUsedOrFilled() throws Exception {
        TextField field = new TextField();
        TextField other = new TextField();
        FloatingField floating = fx(() -> {
            FloatingField built = new FloatingField("Player 1 name", field);
            content.getChildren().addAll(built, other);
            return built;
        });
        waitThen("the unused label to rest inside", () -> hasFocus(other) && labelRests(floating, false), () -> {
            assertFalse(field.isFocused());
            assertTrue(labelIsInside(floating, field), "not used yet");
        });
        waitThen("the focused label to rest on the outline", () -> hasFocus(field) && labelRests(floating, true), () -> {
            assertTrue(field.getText().isEmpty(), "only the focus holds the label up");
            assertFalse(labelIsInside(floating, field), "focused");
            field.setText("Maya");
        });
        waitThen("the filled label to rest on the outline", () -> hasFocus(other) && labelRests(floating, true), () -> {
            assertFalse(field.isFocused(), "only the text holds the label up");
            assertFalse(labelIsInside(floating, field), "filled");
            field.clear();
        });
        waitThen("the emptied label to rest inside", () -> hasFocus(other) && labelRests(floating, false), () -> {
            assertFalse(field.isFocused());
            assertTrue(labelIsInside(floating, field), "empty again");
        });
    }

    @Test
    void typedTextIsReadableInTheDarkTheme() throws Exception {
        TextField filledBefore = new TextField("Maya");
        TextField filledAfter = new TextField();
        PasswordField password = new PasswordField();
        fx(() -> {
            ThemeStylesheet.apply(stage.getScene(), BuiltInPalette.MONTCLAIR.colors(true).asHex());
            content.getChildren().addAll(new FloatingField("A", filledBefore), new FloatingField("B", filledAfter),
                    new FloatingField("C", password));
            return null;
        });
        fx(() -> {
            filledAfter.setText("Daniel");
            password.setText("secret");
            return null;
        });
        Thread.sleep(LONGER_THAN_THE_ANIMATIONS);
        fx(() -> {
            for (TextField field : List.of(filledBefore, filledAfter, password)) {
                Text text = (Text) field.lookupAll(".text").stream()
                        .filter(node -> node instanceof Text t && !t.getText().isEmpty()).findFirst().orElseThrow();
                assertTrue(((Color) text.getFill()).getBrightness() > 0.8, field.getText() + " is " + text.getFill());
            }
            return null;
        });
    }

    @Test
    void alertsKeepTheirOwnerButtonsAndSafeDefault() throws Exception {
        fx(() -> {
            Alert alert = new Alert(Alert.AlertType.CONFIRMATION, "Really?", ButtonType.YES, ButtonType.NO);
            MaterialDialog.prepare(alert, stage);
            assertSame(stage, alert.getOwner());
            assertEquals(List.of(ButtonType.YES, ButtonType.NO), alert.getButtonTypes());
            alert.show();
            assertTrue(alert.isShowing());
            // Closing it from the keyboard or the desktop still counts as the cancelling answer
            alert.close();
            assertEquals(ButtonType.NO, alert.getResult());
            return null;
        });
    }

    @Test
    void windowIsDarkOnlyWhileAnotherIsOpenOverIt() throws Exception {
        List<Alert> alerts = fx(() -> {
            List<Alert> opened = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                Alert alert = new Alert(Alert.AlertType.INFORMATION, "Saved");
                MaterialDialog.prepare(alert, stage);
                alert.show();
                opened.add(alert);
            }
            return opened;
        });
        Thread.sleep(LONGER_THAN_THE_ANIMATIONS);
        fx(() -> {
            assertEquals(-0.32, ((ColorAdjust) content.getEffect()).getBrightness(), 0.001);
            alerts.get(0).close();
            return null;
        });
        Thread.sleep(LONGER_THAN_THE_ANIMATIONS);
        fx(() -> {
            assertEquals(-0.32, ((ColorAdjust) content.getEffect()).getBrightness(), 0.001, "one is still open");
            alerts.get(1).close();
            return null;
        });
        Thread.sleep(LONGER_THAN_THE_ANIMATIONS);
        fx(() -> {
            assertNull(content.getEffect());
            return null;
        });
    }

    @Test
    void switchChangesWithSpaceAndMovesItsThumb() throws Exception {
        MaterialSwitch dark = fx(() -> {
            MaterialSwitch built = new MaterialSwitch("Dark theme");
            content.getChildren().add(built);
            layOut();
            return built;
        });
        Circle thumb = (Circle) dark.lookup(".material-switch-thumb");
        fx(() -> {
            assertEquals(-10, thumb.getTranslateX());
            assertEquals(8, thumb.getRadius());
            dark.requestFocus();
            pressKey(KeyCode.SPACE);
            Event.fireEvent(dark, new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.SPACE, false, false, false, false));
            assertTrue(dark.isSelected());
            return null;
        });
        Thread.sleep(LONGER_THAN_THE_ANIMATIONS);
        fx(() -> {
            assertEquals(10, thumb.getTranslateX());
            assertEquals(12, thumb.getRadius());
            return null;
        });
    }

    private static RadioButton button(ConnectedButtonGroup<?> group, int index) {
        return (RadioButton) group.getChildren().get(index);
    }

    private static List<Double> corners(List<ButtonBase> buttons) {
        buttons.forEach(Node::applyCss);
        return buttons.stream().map(MaterialControlsUiTest::corner).toList();
    }

    /** The bottom-right corner a button is drawn with, which every button of a group but the last shares. */
    private static double corner(Region button) {
        return button.getBackground().getFills().getFirst().getRadii().getBottomRightHorizontalRadius();
    }

    private static boolean labelIsInside(FloatingField floating, Node field) {
        Label label = (Label) floating.lookup(".floating-label");
        Bounds labelBounds = label.getBoundsInParent();
        return labelBounds.getMinY() > field.getBoundsInParent().getMinY();
    }

    /**
     * Whether the label has finished moving to the outline, or back inside the field. Its "raised" state
     * changes before it moves, so a label that is about to leave its place doesn't count as resting.
     */
    private boolean labelRests(FloatingField floating, boolean onOutline) {
        layOut();
        Label label = (Label) floating.lookup(".floating-label");
        double size = ((Scale) label.getTransforms().getFirst()).getX();
        return label.getPseudoClassStates().contains(PseudoClass.getPseudoClass("raised")) == onOutline
                && Math.abs(size - (onOutline ? 0.75 : 1)) < 0.001;
    }

    /**
     * Whether {@code node} has the focus; asks for it if not. A node has it only while its window does,
     * and the desktop may give that to another window, or give it late.
     */
    private boolean hasFocus(Node node) {
        if (!stage.isFocused()) {
            stage.toFront();
            stage.requestFocus();
        }
        if (!node.isFocused()) {
            node.requestFocus();
        }
        return stage.isFocused() && node.isFocused();
    }

    /** A JavaFX focus request alone cannot activate an inactive macOS test process. */
    private static void activateTestApplication() {
        if (Desktop.isDesktopSupported()) {
            Desktop desktop = Desktop.getDesktop();
            if (desktop.isSupported(Desktop.Action.APP_REQUEST_FOREGROUND)) {
                desktop.requestForeground(true);
            }
        }
    }

    /**
     * Runs {@code checks} as soon as {@code ready} is true, in the same JavaFX turn, so that nothing can
     * change between the two. Only the test's own thread sleeps between the attempts.
     */
    private void waitThen(String what, BooleanSupplier ready, Runnable checks) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS);
        while (!fx(() -> {
            boolean isReady = ready.getAsBoolean();
            if (isReady) {
                checks.run();
            }
            return isReady;
        })) {
            if (System.nanoTime() > deadline) {
                fail("Waited " + WAIT_SECONDS + " seconds for " + what
                        + "; the test window has the focus: " + fx(stage::isFocused));
            }
            if (!fx(stage::isFocused)) {
                activateTestApplication();
            }
            Thread.sleep(20);
        }
    }

    private void layOut() {
        content.applyCss();
        content.layout();
    }

    private void pressKey(KeyCode key) {
        Event.fireEvent(stage.getScene().getFocusOwner(),
                new KeyEvent(KeyEvent.KEY_PRESSED, "", "", key, false, false, false, false));
    }

    private static String css(String path) {
        return MaterialControlsUiTest.class.getResource(path).toExternalForm();
    }

    private static <T> T fx(Supplier<T> action) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.complete(action.get());
            } catch (Throwable failure) {
                result.completeExceptionally(failure);
            }
        });
        return result.get(10, TimeUnit.SECONDS);
    }
}

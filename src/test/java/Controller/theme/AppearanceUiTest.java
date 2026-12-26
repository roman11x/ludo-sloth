package Controller.theme;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import Model.theme.BuiltInPalette;
import Model.theme.ColorRole;
import Model.theme.ThemeSettings;
import View.material.MaterialSwitch;
import View.theme.ThemeStylesheet;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.RadioButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.stage.Stage;

/** The Appearance screen in a real window (opt in with {@code -Dsloth.fx.tests=true}). */
@EnabledIfSystemProperty(named = "sloth.fx.tests", matches = "true")
class AppearanceUiTest {

    @TempDir
    private Path folder;
    private Path settings;
    private ThemeController theme;
    private Stage stage;
    private final WaitingTasks background = new WaitingTasks();
    private final WaitingTasks javaFx = new WaitingTasks();
    private OptionalInt wallpaper = OptionalInt.of(0x2060C0);

    @BeforeEach
    void openScreen() throws Exception {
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
        settings = folder.resolve("Ludo Sloth").resolve("appearance.properties");
        fx(() -> {
            Scene scene = new Scene(new Pane(), 800, 600);
            theme = controller(colours -> ThemeStylesheet.apply(scene, colours));
            theme.apply();
            new AppearanceController(scene::setRoot, () -> { }, theme).show();
            stage = new Stage();
            stage.setScene(scene);
            stage.show();
            return null;
        });
    }

    @AfterEach
    void closeWindow() throws Exception {
        fx(() -> {
            stage.close();
            return null;
        });
    }

    @Test
    void screenShowsTheSettingsInUse() throws Exception {
        fx(() -> {
            assertEquals(List.of("Montclair", "Mermaid", "Future City"),
                    options().stream().map(RadioButton::getText).toList());
            assertEquals(List.of(true, false, false), options().stream().map(RadioButton::isSelected).toList());
            assertFalse(darkSwitch().isSelected());
            assertEquals(surface(ThemeSettings.DEFAULT), background());
            return null;
        });
    }

    @Test
    void everyChoiceRecoloursTheOpenScreenAndIsSaved() throws Exception {
        fx(() -> {
            options().get(1).fire();
            assertEquals(surface(new ThemeSettings(BuiltInPalette.MERMAID, false)), background());
            // The words beside the switch work too, once per click
            clickDarkThemeWords(MouseButton.PRIMARY);
            assertTrue(darkSwitch().isSelected());
            assertEquals(surface(new ThemeSettings(BuiltInPalette.MERMAID, true)), background());
            assertFalse(message().isVisible());
            assertEquals(new ThemeSettings(BuiltInPalette.MERMAID, true),
                    controller(colours -> { }).settings());
            return null;
        });
    }

    @Test
    void arrowKeysChooseAPaletteToo() throws Exception {
        fx(() -> {
            stage.getScene().getRoot().layout();
            options().get(0).requestFocus();
            options().get(0).fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.RIGHT,
                    false, false, false, false));
            assertEquals(ThemeSettings.DEFAULT.withPalette(BuiltInPalette.MERMAID), theme.settings());
            return null;
        });
    }

    @Test
    void onlyThePrimaryMouseButtonUsesTheWordsBesideTheSwitch() throws Exception {
        fx(() -> {
            // Checked after each click, because two would switch it on and off again
            for (MouseButton button : List.of(MouseButton.SECONDARY, MouseButton.MIDDLE)) {
                clickDarkThemeWords(button);
                assertFalse(darkSwitch().isSelected(), button + " button");
                assertEquals(ThemeSettings.DEFAULT, theme.settings());
            }
            return null;
        });
    }

    @Test
    void failedSaveIsShownUntilAChoiceIsSavedAgain() throws Exception {
        Path blocked = settings.getParent();
        Files.createFile(blocked);
        fx(() -> {
            darkSwitch().fire();
            assertTrue(message().isVisible());
            assertEquals(surface(ThemeSettings.DEFAULT.withDark(true)), background());
            return null;
        });
        Files.delete(blocked);
        fx(() -> {
            darkSwitch().fire();
            assertFalse(message().isVisible());
            return null;
        });
    }

    private ThemeController controller(Consumer<Map<String, String>> showColours) {
        return new ThemeController(settings, showColours, ThemeSettings.DEFAULT, () -> wallpaper, background, javaFx);
    }

    private void clickDarkThemeWords(MouseButton button) {
        stage.getScene().lookup(".setting-heading").fireEvent(new MouseEvent(MouseEvent.MOUSE_CLICKED,
                1, 1, 1, 1, button, 1, false, false, false, false, button == MouseButton.PRIMARY,
                button == MouseButton.MIDDLE, button == MouseButton.SECONDARY, true, false, true, null));
    }

    private List<RadioButton> options() {
        return stage.getScene().getRoot().lookupAll(".palette-option").stream().map(RadioButton.class::cast).toList();
    }

    private MaterialSwitch darkSwitch() {
        return (MaterialSwitch) stage.getScene().lookup(".material-switch");
    }

    private Node message() {
        return stage.getScene().lookup(".setup-messages");
    }

    private Color background() {
        Region root = (Region) stage.getScene().getRoot();
        root.applyCss();
        return (Color) root.getBackground().getFills().getLast().getFill();
    }

    private static Color surface(ThemeSettings settings) {
        return Color.web(settings.palette().colors(settings.dark()).asHex().get(ColorRole.SURFACE.roleName()));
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

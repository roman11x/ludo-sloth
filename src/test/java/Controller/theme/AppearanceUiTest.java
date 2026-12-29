package Controller.theme;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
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
import View.game.QuestionView;
import View.material.MaterialSwitch;
import View.theme.ThemeStylesheet;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javafx.stage.Window;

/** The Appearance screen in a real window (opt in with {@code -Dsloth.fx.tests=true}). */
@EnabledIfSystemProperty(named = "sloth.fx.tests", matches = "true")
class AppearanceUiTest {

    private static final int BLUE = 0x2060C0;
    // The places of the choices on the screen
    private static final int DESKTOP = 0;
    private static final int MONTCLAIR = 1;
    private static final int MERMAID = 2;
    private static final int FUTURE_CITY = 3;

    @TempDir
    private Path folder;
    private Path settings;
    private ThemeController theme;
    private Stage stage;
    private final WaitingTasks background = new WaitingTasks();
    private final WaitingTasks javaFx = new WaitingTasks();
    private OptionalInt wallpaper = OptionalInt.of(BLUE);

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
            assertEquals(List.of("My desktop", "Montclair", "Mermaid", "Future City"),
                    options().stream().map(RadioButton::getText).toList());
            assertEquals(List.of(false, true, false, false), options().stream().map(RadioButton::isSelected).toList());
            assertFalse(darkSwitch().isSelected());
            assertEquals(surface(ThemeSettings.DEFAULT), background());
            return null;
        });
    }

    @Test
    void everyChoiceRecoloursTheOpenScreenAndIsSaved() throws Exception {
        fx(() -> {
            options().get(MERMAID).fire();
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
            press(MONTCLAIR, KeyCode.RIGHT);
            assertEquals(ThemeSettings.DEFAULT.withPalette(BuiltInPalette.MERMAID), theme.settings());
            return null;
        });
    }

    @Test
    void desktopsColoursArriveOnTheOpenScreen() throws Exception {
        fx(() -> {
            options().get(DESKTOP).fire();
            assertEquals(surface(ThemeSettings.DEFAULT), background(), "not known yet");
            finishLook();
            ThemeSettings found = ThemeSettings.DEFAULT.withDesktop().withDesktopColor(BLUE);
            assertEquals(surface(found), background());
            assertTrue(options().get(DESKTOP).isSelected());
            assertFalse(shows("Your wallpaper"));
            assertEquals(found, controller(colours -> { }).settings());
            return null;
        });
    }

    @Test
    void unreadableWallpaperIsExplainedUntilItCanBeReadOrAPaletteIsChosen() throws Exception {
        fx(() -> {
            wallpaper = OptionalInt.empty();
            options().get(DESKTOP).fire();
            assertFalse(shows("Your wallpaper"), "still looking");
            finishLook();
            assertTrue(shows("Your wallpaper could not be read. Using Montclair instead."));

            wallpaper = OptionalInt.of(BLUE);
            theme.checkDesktop();
            finishLook();
            assertFalse(shows("Your wallpaper"));

            wallpaper = OptionalInt.empty();
            theme.checkDesktop();
            finishLook();
            assertTrue(shows("Your wallpaper could not be read. Using the last colours found."));
            options().get(MERMAID).fire();
            assertFalse(shows("Your wallpaper"));
            return null;
        });
    }

    @Test
    void namesFitInEveryWindowFromTheSmallestUp() throws Exception {
        fx(() -> {
            // Inside a pane, because the desktop may give the window another size than it asks for
            Region screen = (Region) stage.getScene().getRoot();
            stage.getScene().setRoot(new Pane(screen));
            for (int width = 484; width <= 700; width++) {
                screen.resize(width, 441);
                // The second pass is for what the first one arranged differently
                for (int pass = 0; pass < 2; pass++) {
                    screen.applyCss();
                    screen.layout();
                }
                long rows = options().stream().map(Node::getLayoutY).distinct().count();
                assertEquals(width < 568 ? 2 : 1, rows, "rows at width " + width);
                for (RadioButton option : options()) {
                    assertTrue(option.lookupAll(".text").stream().map(Text.class::cast)
                            .anyMatch(text -> text.getText().equals(option.getText())),
                            option.getText() + " is cut off at width " + width);
                }
            }
            return null;
        });
    }

    @Test
    void screenOpenedInANarrowWindowHasTwoRowsAtOnce() throws Exception {
        fx(() -> {
            Pane window = new Pane();
            stage.getScene().setRoot(window);
            new AppearanceController(screen -> window.getChildren().setAll(screen), () -> { }, theme).show();
            Region screen = (Region) window.getChildren().getFirst();
            screen.resize(484, 441);
            screen.applyCss();
            screen.layout();
            assertEquals(2, options().stream().map(Node::getLayoutY).distinct().count());
            return null;
        });
    }

    @Test
    void arrowKeysReachEveryChoiceInANarrowWindow() throws Exception {
        fx(() -> {
            Region screen = (Region) stage.getScene().getRoot();
            stage.getScene().setRoot(new Pane(screen));
            screen.resize(484, 441);
            screen.applyCss();
            screen.layout();
            // As with any radio buttons: right and down go on to the next one, left and up go back
            press(MONTCLAIR, KeyCode.LEFT);
            assertTrue(options().get(DESKTOP).isSelected());
            press(DESKTOP, KeyCode.RIGHT);
            assertTrue(options().get(MONTCLAIR).isSelected());
            press(MONTCLAIR, KeyCode.DOWN);
            assertTrue(options().get(MERMAID).isSelected());
            press(MERMAID, KeyCode.DOWN);
            assertTrue(options().get(FUTURE_CITY).isSelected());
            press(FUTURE_CITY, KeyCode.UP);
            assertTrue(options().get(MERMAID).isSelected());
            return null;
        });
    }

    @Test
    void openQuestionFollowsTheDesktopAndLetsGoWhenItCloses() throws Exception {
        fx(() -> {
            options().get(DESKTOP).fire();
            QuestionView question = new QuestionView();
            question.show(stage.getScene().getRoot(), "Maya", "Easy", "Which?", List.of("A", "B", "C", "D"));
            Window dialog = Window.getWindows().stream().filter(window -> window != stage).findFirst().orElseThrow();
            Scene scene = dialog.getScene();
            List<String> before = List.copyOf(scene.getStylesheets());
            finishLook();
            assertEquals(stage.getScene().getStylesheets(), scene.getStylesheets());
            assertNotEquals(before, scene.getStylesheets());

            dialog.hide();
            List<String> last = List.copyOf(scene.getStylesheets());
            options().get(MERMAID).fire();
            assertEquals(last, scene.getStylesheets(), "a closed window no longer listens");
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

    private void finishLook() {
        background.runNext();
        javaFx.runNext();
    }

    private void press(int option, KeyCode key) {
        options().get(option).requestFocus();
        options().get(option).fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", key, false, false, false, false));
    }

    private boolean shows(String start) {
        return stage.getScene().getRoot().lookupAll(".ludo-hint").stream().map(Label.class::cast)
                .anyMatch(label -> label.isVisible() && label.getText().startsWith(start));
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
        return Color.web(settings.colors().asHex().get(ColorRole.SURFACE.roleName()));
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

package View;

import Controller.admin.BankController;
import Controller.game.GameController;
import Controller.game.ResultsController;
import Controller.menu.MainMenuController;
import Controller.music.MusicController;
import Controller.music.MusicService;
import Controller.sound.SoundController;
import Controller.theme.ThemeController;
import Model.theme.BuiltInPalette;
import Model.theme.ThemeSettings;
import Model.theme.ColorRole;
import View.theme.ThemeStylesheet;
import Controller.music.MusicSettingsController;
import Model.music.MusicSettingsFile;
import Model.game.Game;
import Model.game.GameBuilder;
import Model.player.Player;
import Model.player.PlayerColor;
import View.game.BoardView;
import View.music.MusicPlayerView;
import View.menu.MainMenuView;
import View.sound.SoundPlayer;
import javafx.animation.PauseTransition;
import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.DialogPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
import javafx.util.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static testsupport.MusicFxTestSupport.fx;
import static testsupport.MusicFxTestSupport.waitFor;

/** Tests the same application wrapper and close wiring as production, around a real game. */
@EnabledIfSystemProperty(named = "sloth.fx.tests", matches = "true")
class AppMusicIntegrationTest {
    @TempDir Path folder;
    private MusicService music;
    private ThemeController theme;
    private MusicPlayerView musicView;
    private MusicController musicController;
    private ApplicationLayout layout;
    private ExitBoard board;
    private Game game;
    private GameController gameController;
    private Stage stage;
    private Path history;
    private final AtomicInteger dieCalls = new AtomicInteger();

    @BeforeEach void openGame() throws Exception {
        history = folder.resolve("history.csv");
        fx(() -> {
            View.material.Typography.load();
            music = new MusicService();
            music.setVolume(0);
            musicView = new MusicPlayerView();
            musicController = new MusicController(music, musicView);
            layout = new ApplicationLayout(musicView.getRoot());
            stage = new Stage();
            Scene scene = new Scene(layout, 800, 690);
            theme = new ThemeController(folder.resolve("appearance.properties"), colours -> ThemeStylesheet.apply(scene, colours));
            theme.apply();
            stage.setScene(scene);
            LudoApp.installCloseGuard(stage, layout);
            board = new ExitBoard();
            game = new GameBuilder(List.of(new Player("Green", PlayerColor.GREEN),
                    new Player("Blue", PlayerColor.BLUE)))
                    .standardDie(() -> { dieCalls.incrementAndGet(); return 6; })
                    .firstPlayerStarts().build();
            gameController = new GameController(board, game);
            gameController.setOnMainMenu(() -> {
                gameController.stop();
                layout.showScreen(new Region());
            });
            new ResultsController(layout::showScreen, () -> { }, () -> { }, history)
                    .showWhenOver(gameController);
            layout.showScreen(board.getRoot());
            stage.show();
            return null;
        });
    }

    @AfterEach void cleanUp() throws Exception {
        fx(() -> {
            gameController.stop();
            stage.hide();
            musicController.close();
            music.close();
            theme.close();
            return null;
        });
    }

    private static Button button(Parent root, String text) {
        return root.lookupAll(".button").stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(b -> b.getText().equals(text) || text.equals(b.getAccessibleText())).findFirst().orElseThrow();
    }

    private static void space(Node target) {
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, " ", " ", KeyCode.SPACE,
                false, false, false, false));
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_RELEASED, " ", " ", KeyCode.SPACE,
                false, false, false, false));
    }

    private List<Object> snapshotGame() {
        Map<Model.board.Position, List<Model.player.Piece>> occupancy = new HashMap<>();
        game.board().occupancy().forEach((position, pieces) -> occupancy.put(position, List.copyOf(pieces)));
        return List.of(Map.copyOf(occupancy), game.turnManager().currentPlayer(), game.turnManager().phase(),
                List.copyOf(game.legalMoves()), List.copyOf(game.ranking()), game.pendingSquareEffect(),
                game.pendingQuestion(), game.pendingOpponentMove(), game.isFinished());
    }

    @Test void normalMenuSetupHistoryAndAdministrationNavigationKeepsTheSameMusicBar() throws Exception {
        var bank = new BankController(folder.resolve("questions.enc"));
        fx(() -> {
            gameController.stop();
            var menu = new MainMenuController(layout::showScreen, bank, theme,
                    new SoundController(SoundPlayer.SILENT, folder.resolve("sounds.properties")));
            menu.show();
            Parent menuRoot = layout.currentScreen();
            button(menuRoot, "Start New Game").fire();
            assertNotSame(menuRoot, layout.currentScreen());
            assertSame(musicView.getRoot(), layout.getBottom());
            menu.show();
            button(layout.currentScreen(), "Game History").fire();
            assertNotSame(menuRoot, layout.currentScreen());
            menu.show();
            menu.openAdministration();
            assertNotSame(menuRoot, layout.currentScreen());
            menu.show();
            assertSame(menuRoot, layout.currentScreen());
            assertSame(musicView.getRoot(), layout.getBottom());
            assertSame(layout, stage.getScene().getRoot());
            assertEquals(MusicService.Status.EMPTY, music.status());
            return null;
        });
    }

    @Test void cancelledCloseKeepsGameAndMusicPlayingAndConfirmedCloseDoesNotSaveUnfinishedGame() throws Exception {
        Path mp3 = silentMp3();
        fx(() -> { music.addTracks(List.of(mp3)); music.play(); return null; });
        waitFor(() -> music.status() == MusicService.Status.PLAYING);
        fx(() -> {
            List<Object> before = snapshotGame();
            Event.fireEvent(stage, new WindowEvent(stage, WindowEvent.WINDOW_CLOSE_REQUEST));
            assertTrue(stage.isShowing());
            assertEquals(1, board.confirmations);
            assertEquals(before, snapshotGame());
            assertEquals(MusicService.Status.PLAYING, music.status());
            assertEquals(mp3, music.currentTrack());
            board.allowExit = true;
            Event.fireEvent(stage, new WindowEvent(stage, WindowEvent.WINDOW_CLOSE_REQUEST));
            assertFalse(stage.isShowing());
            assertEquals(2, board.confirmations);
            assertEquals(before, snapshotGame());
            return null;
        });
        assertFalse(Files.exists(history));
    }

    @Test void menuCloseNeverUsesThePreviousGamesGuard() throws Exception {
        fx(() -> {
            gameController.stop();
            layout.showScreen(new Region());
            Event.fireEvent(stage, new WindowEvent(stage, WindowEvent.WINDOW_CLOSE_REQUEST));
            assertFalse(stage.isShowing());
            assertEquals(0, board.confirmations);
            return null;
        });
    }

    @Test void spaceOnMusicControlsDoesNotRollButSpaceOnTheGameStillRollsOnce() throws Exception {
        fx(() -> {
            List<Object> before = snapshotGame();
            var toggle = (ToggleButton) musicView.getRoot().lookup("#music-playlist-toggle");
            toggle.requestFocus();
            space(toggle);
            assertTrue(toggle.isSelected(), "Music buttons retain normal keyboard operation");
            assertEquals(0, dieCalls.get());
            assertEquals(before, snapshotGame());
            var roll = board.getDiceView().getRoot().lookupAll(".button").stream()
                    .filter(Button.class::isInstance).map(Button.class::cast)
                    .filter(b -> b.getText().startsWith("Roll")).findFirst().orElseThrow();
            roll.requestFocus();
            Event.fireEvent(roll, new KeyEvent(KeyEvent.KEY_PRESSED, " ", " ", KeyCode.SPACE,
                    false, false, false, false));
            Event.fireEvent(roll, new KeyEvent(KeyEvent.KEY_PRESSED, " ", " ", KeyCode.SPACE,
                    false, false, false, false));
            Event.fireEvent(roll, new KeyEvent(KeyEvent.KEY_RELEASED, " ", " ", KeyCode.SPACE,
                    false, false, false, false));
            assertEquals(1, dieCalls.get(), "The existing one-roll-per-key-press rule remains intact");
            return null;
        });
    }

    @Test void initialKeyboardFocusStaysInTheGameInsteadOfJumpingToTheMusicBar() throws Exception {
        waitFor(() -> stage.getScene().getFocusOwner() != null);
        fx(() -> {
            assertTrue(layout.containsInCurrentScreen(stage.getScene().getFocusOwner()),
                    "Default focus must remain in the game; music is reached by explicit navigation");
            return null;
        });
    }

    @Test void returningToMainMenuStillRequiresConfirmationAndKeepsTheMusicBar() throws Exception {
        fx(() -> {
            Parent current = layout.currentScreen();
            List<Object> before = snapshotGame();
            var back = button(board.getRoot(), "Back to Main Menu");
            back.fire();
            assertEquals(1, board.confirmations);
            assertSame(current, layout.currentScreen());
            assertEquals(before, snapshotGame());
            board.allowExit = true;
            back.fire();
            assertEquals(2, board.confirmations);
            assertNotSame(current, layout.currentScreen());
            assertSame(musicView.getRoot(), layout.getBottom());
            return null;
        });
        assertFalse(Files.exists(history));
    }

    @Test void unsavedResultsWarningStillComesFromTheCurrentScreenInsideTheWrapper() throws Exception {
        fx(() -> {
            gameController.stop();
            ResultsController results = new ResultsController(layout::showScreen, () -> { }, () -> { }, folder);
            results.showRandomGame(List.of("Green", "Blue"), List.of("Green", "Blue"));
            Parent resultsRoot = layout.currentScreen();
            AtomicBoolean answered = new AtomicBoolean();
            PauseTransition answer = new PauseTransition(Duration.millis(100));
            answer.setOnFinished(event -> {
                for (Window window : List.copyOf(Window.getWindows())) {
                    if (window.getScene() != null && window.getScene().getRoot() instanceof DialogPane pane) {
                        var stay = pane.getButtonTypes().stream()
                                .filter(type -> type.getText().equals("Stay here")).findFirst();
                        if (stay.isPresent()) {
                            answered.set(true);
                            ((Button) pane.lookupButton(stay.get())).fire();
                            return;
                        }
                    }
                }
            });
            answer.play();
            Event.fireEvent(stage, new WindowEvent(stage, WindowEvent.WINDOW_CLOSE_REQUEST));
            assertTrue(answered.get());
            assertTrue(stage.isShowing());
            assertSame(resultsRoot, layout.currentScreen());
            assertSame(musicView.getRoot(), layout.getBottom());
            return null;
        });
    }

    @Test void musicControlsFitAtMinimumWidthWithThePlaylistOpenAndClosed() throws Exception {
        fx(() -> { stage.setWidth(500); stage.setHeight(570); return null; });
        waitFor(() -> stage.getScene().getWidth() <= 500);
        fx(() -> {
            for (boolean expand : new boolean[]{false, true}) {
                ((ToggleButton) musicView.getRoot().lookup("#music-playlist-toggle")).setSelected(expand);
                layout.applyCss();
                layout.layout();
                var volumeGroup = (javafx.scene.layout.HBox) musicView.getRoot().lookup("#music-volume-group");
                volumeGroup.getOnMouseEntered().handle(null);
                layout.applyCss(); layout.layout();
                var playlistButton = (ToggleButton) musicView.getRoot().lookup("#music-playlist-toggle");
                assertTrue(playlistButton.getWidth() + 0.5 >= playlistButton.prefWidth(-1),
                        "Playlist caption stays fully visible at the minimum window width");
                for (String id : List.of("previous", "play", "next", "volume", "volume-button", "time", "progress", "add", "playlist-toggle")) {
                    Node control = musicView.getRoot().lookup("#music-" + id);
                    Bounds bounds = control.localToScene(control.getBoundsInLocal());
                    assertTrue(bounds.getMinX() >= -1, id);
                    assertTrue(bounds.getMaxX() <= stage.getScene().getWidth() + 1, id);
                    assertTrue(bounds.getMaxY() <= stage.getScene().getHeight() + 1, id);
                }
                ScrollPane screens=(ScrollPane)layout.getCenter();
                Bounds viewport=screens.lookup(".viewport").localToScene(screens.lookup(".viewport").getBoundsInLocal());
                Node boardBase=board.getRoot().lookup(".board-base");
                Bounds drawnBoard=boardBase.localToScene(boardBase.getBoundsInLocal());
                assertTrue(drawnBoard.getWidth()>0 && drawnBoard.getHeight()>0);
                assertTrue(drawnBoard.getMinY()>=viewport.getMinY()-1,"board top stays visible");
                assertTrue(drawnBoard.getMaxY()<=viewport.getMaxY()+1,"board bottom stays visible");
                Button menu=button(board.getRoot(),"Back to Main Menu");
                Bounds menuBounds=menu.localToScene(menu.getBoundsInLocal());
                assertTrue(menuBounds.getMaxY()<=viewport.getMaxY()+1,"game exit remains visible");
                Button roll=board.getDiceView().getRoot().lookupAll(".button").stream().filter(Button.class::isInstance)
                        .map(Button.class::cast).filter(action->action.getText().startsWith("Roll")).findFirst().orElseThrow();
                Bounds rollBounds=roll.localToScene(roll.getBoundsInLocal());
                assertTrue(rollBounds.getMaxY()<=viewport.getMaxY()+1,"dice action remains visible");
                assertTrue(layout.currentScreen().getBoundsInParent().getHeight() > 0);
            }
            String screenshot = System.getProperty("sloth.music.ui.screenshot");
            if (screenshot != null) saveScreenshot(screenshot);
            return null;
        });
    }

    @Test void mainMenuActionsRemainReachableWhenThePlaylistIsOpenInASmallWindow() throws Exception {
        fx(() -> {
            gameController.stop();
            layout.showScreen(new MainMenuView().getRoot());
            stage.setWidth(500);
            stage.setHeight(570);
            ((ToggleButton) musicView.getRoot().lookup("#music-playlist-toggle")).setSelected(true);
            return null;
        });
        waitFor(() -> stage.getScene().getWidth() <= 500);
        fx(() -> {
            layout.applyCss();
            layout.layout();
            ScrollPane screens = (ScrollPane) layout.getCenter();
            screens.setVvalue(1);
            screens.layout();
            Bounds viewport = screens.lookup(".viewport").localToScene(
                    screens.lookup(".viewport").getBoundsInLocal());
            Bounds lastAction = button(layout.currentScreen(), "Question Administration")
                    .localToScene(button(layout.currentScreen(), "Question Administration").getBoundsInLocal());
            assertTrue(lastAction.getMaxY() <= viewport.getMaxY() + 1);
            assertTrue(lastAction.getMinY() >= viewport.getMinY() - 1);
            assertTrue(viewport.getMaxY() <= musicView.getRoot().localToScene(
                    musicView.getRoot().getBoundsInLocal()).getMinY() + 1);
            layout.showScreen(new MainMenuView().getRoot());
            assertEquals(screens.getVmin(), screens.getVvalue(), "A new screen starts at the top");
            assertEquals(screens.getHmin(), screens.getHvalue());
            return null;
        });
    }

    @Test void sharedMaterialMusicControlsFollowTheActualLightAndDarkStylesheets() throws Exception {
        Path song=Files.writeString(folder.resolve("theme-song.mp3"), "placeholder");
        fx(() -> {
            music.addTracks(List.of(song));
            var toggle=(ToggleButton)musicView.getRoot().lookup("#music-playlist-toggle");
            assertInstanceOf(View.material.MaterialToggleButton.class,toggle);
            toggle.setSelected(true);
            var list=(javafx.scene.control.ListView<?>)musicView.getRoot().lookup("#music-playlist");
            list.getSelectionModel().select(0);
            for (BuiltInPalette palette : BuiltInPalette.values()) {
              for (boolean dark : new boolean[] {false, true}) {
                ThemeSettings settings = new ThemeSettings(palette, dark);
                theme.preview(settings);
                var colors = settings.colors().asHex();
                layout.applyCss();layout.layout();
                Button add=(Button)musicView.getRoot().lookup("#music-add");
                Button play=(Button)musicView.getRoot().lookup("#music-play");
                for(String id:List.of("previous","play","next","add","remove","play-selected")) {
                    Button action=(Button)musicView.getRoot().lookup("#music-"+id);
                    assertInstanceOf(View.material.MaterialButton.class,action);
                    assertEquals(14,action.getFont().getSize(),0.01);
                    assertTrue(action.getFont().getFamily().startsWith("Inter"));
                }
                assertEquals(javafx.scene.paint.Color.web(colors.get(ColorRole.PRIMARY.roleName())),play.getBackground().getFills().getFirst().getFill());
                assertEquals(javafx.scene.paint.Color.web(colors.get(ColorRole.ON_PRIMARY.roleName())),play.getTextFill());
                assertEquals(javafx.scene.paint.Color.web(colors.get(ColorRole.SECONDARY_CONTAINER.roleName())),add.getBackground().getFills().getFirst().getFill());
                assertEquals(javafx.scene.paint.Color.web(colors.get(ColorRole.ON_SECONDARY_CONTAINER.roleName())),add.getTextFill());
                assertEquals(javafx.scene.paint.Color.web(colors.get(ColorRole.SURFACE_CONTAINER.roleName())),
                        ((Region)musicView.getRoot()).getBackground().getFills().getFirst().getFill());
                assertEquals(javafx.scene.paint.Color.web(colors.get(ColorRole.ON_SURFACE_VARIANT.roleName())),
                        ((Label)musicView.getRoot().lookup("#music-status")).getTextFill());
                assertEquals(javafx.scene.paint.Color.web(colors.get(ColorRole.ON_SECONDARY_CONTAINER.roleName())),toggle.getTextFill());
                var selected=(javafx.scene.control.ListCell<?>)list.lookupAll(".list-cell").stream()
                        .filter(node->node instanceof javafx.scene.control.ListCell<?> cell&&cell.getIndex()==0).findFirst().orElseThrow();
                assertEquals(javafx.scene.paint.Color.web(colors.get(ColorRole.ON_SECONDARY_CONTAINER.roleName())),selected.getTextFill());
                assertEquals(javafx.scene.paint.Color.web(colors.get(ColorRole.SECONDARY_CONTAINER.roleName())),selected.getBackground().getFills().getFirst().getFill());
            }
            }
            assertFalse(layout.getCenter().getStyle().contains("white"));
            return null;
        });
    }

    @Test void appearanceChoicesKeepThePlaylistVolumeAndGameStateAcrossNavigation() throws Exception {
        Path song = Files.writeString(folder.resolve("appearance-song.mp3"), "placeholder");
        var bank = new BankController(folder.resolve("appearance-bank.enc"));
        fx(() -> {
            music.addTracks(List.of(song));
            music.setVolume(0.37);
            List<Object> before = snapshotGame();
            var menu = new MainMenuController(layout::showScreen, bank, theme,
                    new SoundController(SoundPlayer.SILENT, folder.resolve("sounds.properties")));
            menu.show();
            button(layout.currentScreen(), "Appearance").fire();
            layout.applyCss();
            layout.layout();
            var choice = layout.currentScreen().lookupAll(".palette-option").stream()
                    .filter(javafx.scene.control.RadioButton.class::isInstance)
                    .map(javafx.scene.control.RadioButton.class::cast)
                    .filter(option -> option.getText().equals("Future City")).findFirst().orElseThrow();
            choice.fire();
            ((View.material.MaterialSwitch)layout.currentScreen().lookup(".material-switch")).fire();
            assertEquals(BuiltInPalette.FUTURE_CITY, theme.settings().palette());
            assertTrue(theme.settings().dark());
            assertEquals(List.of(song), List.copyOf(music.tracks()));
            assertEquals(0.37, music.volume());
            assertEquals(before, snapshotGame());
            assertSame(musicView.getRoot(), layout.getBottom());
            button(layout.currentScreen(), "Back to Main Menu").fire();
            button(layout.currentScreen(), "Start New Game").fire();
            assertEquals(List.of(song), List.copyOf(music.tracks()));
            assertEquals(0.37, music.volume());
            assertSame(musicView.getRoot(), layout.getBottom());
            return null;
        });
    }

    @Test void musicButtonsAndPlaylistToggleUseTheSharedPressAnimation() throws Exception {
        List<javafx.scene.control.ButtonBase> actions=fx(() -> {
            layout.applyCss();layout.layout();
            var controls=List.of((javafx.scene.control.ButtonBase)musicView.getRoot().lookup("#music-add"),
                    (javafx.scene.control.ButtonBase)musicView.getRoot().lookup("#music-playlist-toggle"));
            controls.forEach(javafx.scene.control.ButtonBase::arm);
            return controls;
        });
        waitFor(() -> {
            layout.applyCss();
            return actions.stream().allMatch(button->!button.getStyle().isEmpty()
                    &&Math.abs(button.getBackground().getFills().getFirst().getRadii().getTopLeftHorizontalRadius()-8)<0.1);
        });
        fx(() -> {actions.forEach(javafx.scene.control.ButtonBase::disarm);return null;});
        waitFor(() -> actions.stream().allMatch(button->button.getStyle().isEmpty()));
        fx(() -> {
            layout.applyCss();
            actions.forEach(button->assertTrue(button.getBackground().getFills().getFirst().getRadii().getTopLeftHorizontalRadius()>=button.getHeight()/2));
            return null;
        });
    }

    @Test void failedMusicImportShowsWarningWithoutChangingGameAndRollStillWorks() throws Exception {
        Path blocked = Files.writeString(folder.resolve("blocked-library"), "Not a directory");
        Path song = Files.writeString(folder.resolve("song.mp3"), "audio");
        MusicSettingsController persistence = fx(() -> {
            musicController.close();
            var settings = new MusicSettingsController(music,
                    new MusicSettingsFile(folder.resolve("music/settings.properties")),
                    new Model.music.MusicLibrary(blocked));
            musicController = new MusicController(music, musicView, settings);
            return settings;
        });
        try {
            waitFor(persistence::isLoaded);
            List<Object> before = fx(this::snapshotGame);
            fx(() -> { persistence.importTracks(List.of(song)); return null; });
            waitFor(() -> !persistence.isImporting() && !persistence.error().isBlank());
            fx(() -> {
                Label warning = (Label) musicView.getRoot().lookup("#music-error");
                assertTrue(warning.isVisible());
                assertTrue(warning.getText().contains("Could not import"));
                assertTrue(music.tracks().isEmpty());
                assertEquals(before, snapshotGame());
                Button roll = board.getDiceView().getRoot().lookupAll(".button").stream()
                        .filter(Button.class::isInstance).map(Button.class::cast)
                        .filter(b -> b.getText().startsWith("Roll")).findFirst().orElseThrow();
                assertFalse(roll.isDisabled()); roll.fire();
                assertEquals(1, dieCalls.get());
                assertFalse(game.legalMoves().isEmpty());
                return null;
            });
            assertEquals("audio", Files.readString(song));
            assertFalse(Files.exists(history));
        } finally { fx(() -> { persistence.close(); return null; }); }
    }

    @Test void failedMusicAutosaveShowsInlineWarningAndGameStillRollsAndCanRecover() throws Exception {
        Path blocked = Files.writeString(folder.resolve("blocked-music"), "Not a directory");
        MusicSettingsFile file = new MusicSettingsFile(blocked.resolve("settings.properties"));
        MusicSettingsController persistence = fx(() -> {
            musicController.close();
            var settings = new MusicSettingsController(music, file);
            musicController = new MusicController(music, musicView, settings);
            return settings;
        });
        try {
            waitFor(persistence::isLoaded);
            List<Object> before = fx(this::snapshotGame);
            fx(() -> { ((Slider) musicView.getRoot().lookup("#music-volume")).setValue(42); return null; });
            waitFor(() -> persistence.error().contains("Could not save"));
            fx(() -> {
                Label warning = (Label) musicView.getRoot().lookup("#music-error");
                assertTrue(warning.isVisible());
                assertTrue(warning.getText().contains("this session"));
                assertEquals(0.42, music.volume(), 0.00001);
                assertEquals(before, snapshotGame());
                Button roll = board.getDiceView().getRoot().lookupAll(".button").stream()
                        .filter(Button.class::isInstance).map(Button.class::cast)
                        .filter(b -> b.getText().startsWith("Roll")).findFirst().orElseThrow();
                assertFalse(roll.isDisabled());
                roll.fire();
                assertEquals(1, dieCalls.get());
                assertFalse(game.legalMoves().isEmpty());
                return null;
            });
            Files.delete(blocked);
            fx(() -> { ((Slider) musicView.getRoot().lookup("#music-volume")).setValue(43); return null; });
            waitFor(() -> persistence.error().isEmpty());
            assertEquals(0.43, file.load().settings().volume(), 0.00001);
            assertFalse(Files.exists(history), "Music saving must never save an unfinished game");
        } finally {
            fx(() -> { persistence.close(); return null; });
        }
    }

    private void saveScreenshot(String path) {
        try {
            var image = layout.snapshot(null, null);
            int width = (int) image.getWidth(), height = (int) image.getHeight();
            int[] pixels = new int[width * height];
            image.getPixelReader().getPixels(0, 0, width, height,
                    javafx.scene.image.PixelFormat.getIntArgbInstance(), pixels, 0, width);
            var buffered = new java.awt.image.BufferedImage(width, height, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            buffered.setRGB(0, 0, width, height, pixels, 0, width);
            javax.imageio.ImageIO.write(buffered, "png", Path.of(path).toFile());
        } catch (Exception failure) { throw new AssertionError(failure); }
    }

    private Path silentMp3() throws Exception {
        byte[] bytes = new byte[417 * 400];
        for (int i = 0; i < bytes.length; i += 417) {
            bytes[i] = (byte) 0xff;
            bytes[i + 1] = (byte) 0xfb;
            bytes[i + 2] = (byte) 0x90;
        }
        return Files.write(folder.resolve("silent.mp3"), bytes);
    }

    private static final class ExitBoard extends BoardView {
        boolean allowExit;
        int confirmations;
        @Override public boolean confirmLeaveGame() { confirmations++; return allowExit; }
    }
}

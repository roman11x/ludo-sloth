package Controller.music;

import View.ApplicationLayout;
import View.music.MusicPlayerView;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.Slider;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.event.Event;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static Controller.music.MusicService.Status.*;
import static org.junit.jupiter.api.Assertions.*;
import static testsupport.MusicFxTestSupport.fx;

/** Real JavaFX controls with a fake audio backend: no audible playback or OS file dialogs. */
@EnabledIfSystemProperty(named = "sloth.fx.tests", matches = "true")
class MusicControllerTest {
    @TempDir Path folder;
    private Path first, second;
    private MusicService music;
    private MusicPlayerView view;
    private MusicController controller;
    private final List<Player> players = new ArrayList<>();
    private List<Path> chosen;
    private Window pickerOwner;
    private RuntimeException pickerFailure;
    private boolean loading;
    private Stage stage;

    @BeforeEach void prepare() throws Exception {
        first = Files.writeString(folder.resolve("سبع أرواح.mp3"), "test placeholder");
        second = Files.writeString(folder.resolve("שיר שני.mp3"), "test placeholder");
        fx(() -> {
            music = new MusicService(file -> {
                Player player = new Player();
                if (loading) player.state = LOADING;
                players.add(player);
                return player;
            }, () -> { });
            view = new MusicPlayerView();
            controller = new MusicController(music, view, owner -> {
                pickerOwner = owner;
                if (pickerFailure != null) throw pickerFailure;
                return chosen;
            });
            return null;
        });
    }

    @AfterEach void cleanUp() throws Exception {
        fx(() -> {
            if (stage != null) stage.hide();
            controller.close();
            music.close();
            return null;
        });
    }

    private Button button(String id) { return (Button) view.getRoot().lookup("#music-" + id); }
    private Slider volume() { return (Slider) view.getRoot().lookup("#music-volume"); }
    @SuppressWarnings("unchecked")
    private ListView<Path> list() { return (ListView<Path>) view.getRoot().lookup("#music-playlist"); }
    private Label label(String id) { return (Label) view.getRoot().lookup("#music-" + id); }
    private void addBoth() { chosen = List.of(first, second); button("add").fire(); }

    @Test void emptyPlaylistDisablesPlaybackButAllowsAddingAndVolume() throws Exception {
        fx(() -> {
            assertTrue(button("play").isDisabled());
            assertTrue(button("next").isDisabled());
            assertTrue(button("previous").isDisabled());
            assertFalse(button("add").isDisabled());
            assertFalse(volume().isDisabled());
            assertEquals("Music volume: 50%", volume().getAccessibleText());
            assertTrue(players.isEmpty());
            return null;
        });
    }

    @Test void addButtonUsesTheCurrentWindowAndDoesNotAutoplay() throws Exception {
        fx(() -> {
            stage = new Stage();
            stage.setScene(new Scene(new ApplicationLayout(view.getRoot()), 800, 690));
            addBoth();
            assertSame(stage, pickerOwner);
            assertEquals(List.of(first, second), music.tracks());
            assertEquals(List.of(first, second), list().getItems());
            assertFalse(button("play").isDisabled());
            assertTrue(players.isEmpty());
            return null;
        });
    }

    @Test void cancellingFileSelectionPreservesPlaybackAndPlaylist() throws Exception {
        fx(() -> {
            addBoth();
            button("play").fire();
            Player current = players.getFirst();
            chosen = null;
            button("add").fire();
            chosen = List.of();
            button("add").fire();
            assertEquals(List.of(first, second), music.tracks());
            assertEquals(first, music.currentTrack());
            assertEquals(PLAYING, music.status());
            assertEquals(1, players.size());
            assertEquals(0, current.disposals);
            return null;
        });
    }

    @Test void playPausePreviousAndNextButtonsControlTheSameService() throws Exception {
        fx(() -> {
            addBoth();
            button("play").fire();
            assertEquals(PLAYING, music.status());
            assertEquals("Pause music", button("play").getAccessibleText());
            button("play").fire();
            assertEquals(PAUSED, music.status());
            assertEquals("Play music", button("play").getAccessibleText());
            button("next").fire();
            assertEquals(second, music.currentTrack());
            assertEquals(READY, music.status());
            button("play").fire();
            button("previous").fire();
            assertEquals(first, music.currentTrack());
            assertEquals(PLAYING, music.status());
            assertEquals(first.getFileName().toString(), label("track").getText());
            return null;
        });
    }

    @Test void sliderAndServiceVolumeStayInSyncWithoutFeedbackLoops() throws Exception {
        fx(() -> {
            addBoth();
            button("play").fire();
            volume().setValue(27);
            assertEquals(0.27, music.volume(), 0.00001);
            assertEquals(0.27, players.getLast().volume, 0.00001);
            music.setVolume(0.81);
            assertEquals(81, volume().getValue(), 0.00001);
            assertEquals("Music volume: 81%", volume().getAccessibleText());
            button("next").fire();
            assertEquals(0.81, players.getLast().volume, 0.00001);
            return null;
        });
    }

    @Test void playlistCanBeExpandedAndSelectedSongPlayedWithEnter() throws Exception {
        fx(() -> {
            addBoth();
            var toggle = (ToggleButton) view.getRoot().lookup("#music-playlist-toggle");
            assertEquals("Playlist (2)", toggle.getText());
            assertFalse(view.getRoot().lookup("#music-playlist-panel").isVisible());
            toggle.fire();
            assertTrue(view.getRoot().lookup("#music-playlist-panel").isVisible());
            list().getSelectionModel().select(1);
            Event.fireEvent(list(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER,
                    false, false, false, false));
            assertEquals(second, music.currentTrack());
            assertEquals(PLAYING, music.status());
            assertEquals(second.toString(), label("track").getTooltip().getText());
            return null;
        });
    }

    @Test void selectingARowIsNotUndoneByVolumeUpdatesAndPlaySelectedUsesThatRow() throws Exception {
        fx(() -> {
            addBoth();
            button("play").fire();
            list().getSelectionModel().select(1);
            volume().setValue(20);
            assertEquals(second, list().getSelectionModel().getSelectedItem());
            button("play-selected").fire();
            assertEquals(second, music.currentTrack());
            assertEquals(PLAYING, music.status());
            return null;
        });
    }

    @Test void automaticTransitionUpdatesTrackLabelSelectionAndPlayPauseState() throws Exception {
        fx(() -> {
            addBoth();
            button("play").fire();
            players.getLast().emit(ENDED);
            assertEquals(second.getFileName().toString(), label("track").getText());
            assertEquals(1, list().getSelectionModel().getSelectedIndex());
            assertEquals("Pause music", button("play").getAccessibleText());
            assertEquals("Playing", label("status").getText());
            return null;
        });
    }

    @Test void loadingCanBePausedBeforeNativePlaybackIsReady() throws Exception {
        fx(() -> {
            loading = true;
            addBoth();
            button("play").fire();
            assertEquals(LOADING, music.status());
            assertEquals("Pause music", button("play").getAccessibleText());
            button("play").fire();
            assertFalse(music.isPlaybackRequested());
            assertEquals("Play music", button("play").getAccessibleText());
            players.getLast().emit(READY);
            assertEquals("Play music", button("play").getAccessibleText());
            return null;
        });
    }

    @Test void pickerAndCodecFailuresAreShownInlineAndDoNotOpenModalDialogs() throws Exception {
        fx(() -> {
            pickerFailure = new IllegalStateException("Cannot open file picker");
            assertDoesNotThrow(() -> button("add").fire());
            assertTrue(label("error").isVisible());
            assertTrue(label("error").getText().contains("Cannot open file picker"));
            pickerFailure = null;
            addBoth();
            button("play").fire();
            players.getLast().error.accept("Corrupt MP3");
            assertEquals(PLAYING, music.status());
            assertEquals(second, music.currentTrack());
            assertEquals("Pause music", button("play").getAccessibleText());
            assertTrue(label("error").isVisible());
            assertTrue(label("error").getTooltip().getText().contains("Corrupt MP3"));
            assertTrue(music.load(second));
            assertFalse(label("error").isVisible(), "Explicit song selection clears the old warning");
            return null;
        });
    }

    @Test void closingControllerDisconnectsControlsWithoutClosingTheApplicationPlayer() throws Exception {
        fx(() -> {
            addBoth();
            button("play").fire();
            controller.close();
            controller.close();
            button("next").fire();
            volume().setValue(90);
            assertEquals(first, music.currentTrack());
            assertEquals(PLAYING, music.status());
            assertEquals(0.5, music.volume());
            music.setVolume(0.3);
            assertEquals(90, volume().getValue(), "The disposed view no longer observes the service");
            assertTrue(button("add").isDisabled());
            return null;
        });
    }

    @Test void playbackControlsUseOnlyThemedIconsWithAccessibleNamesAndTooltips() throws Exception {
        fx(() -> {
            addBoth();
            for (String id : List.of("previous", "play", "next")) {
                Button control = button(id);
                assertEquals("", control.getText());
                var icon = assertInstanceOf(javafx.scene.shape.SVGPath.class, control.getGraphic());
                assertFalse(icon.getContent().isBlank());
                assertEquals(control.getTextFill(), icon.getFill());
                assertEquals(control.getAccessibleText(), control.getTooltip().getText());
            }
            var icon = (javafx.scene.shape.SVGPath) button("play").getGraphic();
            String triangle = icon.getContent();
            button("play").fire();
            assertNotEquals(triangle, icon.getContent());
            assertEquals("Pause music", button("play").getTooltip().getText());
            button("play").fire();
            assertEquals(triangle, icon.getContent());
            assertEquals("Play music", button("play").getTooltip().getText());
            return null;
        });
    }

    @Test void selectedSongCanBeRemovedUsingTheVisibleButtonOrDeleteKey() throws Exception {
        fx(() -> {
            assertTrue(button("remove").isDisabled());
            addBoth();
            ((ToggleButton)view.getRoot().lookup("#music-playlist-toggle")).fire();
            list().getSelectionModel().select(second);
            assertFalse(button("remove").isDisabled());
            assertEquals("Remove song", button("remove").getText());
            button("remove").fire();
            assertEquals(List.of(first), List.copyOf(music.tracks()));
            assertTrue(Files.isRegularFile(second), "Removing an entry must preserve its audio file");
            list().getSelectionModel().select(first);
            list().fireEvent(new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_PRESSED,
                    "", "", javafx.scene.input.KeyCode.DELETE, false, false, false, false));
            assertTrue(music.tracks().isEmpty());
            assertTrue(button("remove").isDisabled());
            assertTrue(button("play").isDisabled());
            assertTrue(Files.isRegularFile(first));
            return null;
        });
    }

    @Test void serviceShutdownDisablesAllControls() throws Exception {
        fx(() -> {
            addBoth();
            music.close();
            assertTrue(button("play").isDisabled());
            assertTrue(button("add").isDisabled());
            assertTrue(button("next").isDisabled());
            assertTrue(volume().isDisabled());
            return null;
        });
    }

    @Test void timelineFollowsTheBackendAndDraggingCommitsOneSeekOnRelease() throws Exception {
        fx(() -> {
            addBoth();
            var slider = (Slider)view.getRoot().lookup("#music-progress");
            assertTrue(slider.isDisabled());
            button("play").fire();
            var backend = players.getLast();
            backend.time.accept(75.0, 600.0);
            assertEquals("1:15 / 10:00", label("time").getText());
            assertFalse(slider.isDisabled());
            assertEquals(75, slider.getValue());
            assertEquals(0, backend.seeks);
            slider.setValueChanging(true);
            slider.setValue(240);
            backend.time.accept(76.0, 600.0);
            assertEquals(240, slider.getValue(), "Progress callbacks must not move the thumb during a drag");
            assertEquals(0, backend.seeks);
            slider.setValueChanging(false);
            assertEquals(1, backend.seeks);
            assertEquals(240, backend.sought);
            assertEquals(PLAYING, music.status());
            button("play").fire();
            slider.setValue(30);
            assertEquals(30, backend.sought);
            assertEquals(PAUSED, music.status());
            backend.time.accept(3700.0, 7200.0);
            assertEquals("1:01:40 / 2:00:00", label("time").getText());
            button("next").fire();
            assertEquals("0:00 / 0:00", label("time").getText());
            assertTrue(slider.isDisabled());
            return null;
        });
    }

    @Test void volumeSliderAppearsOnHoverAndTheTimeIsToItsRight() throws Exception {
        fx(() -> {
            var group = (javafx.scene.layout.HBox)view.getRoot().lookup("#music-volume-group");
            assertFalse(volume().isVisible());
            assertFalse(volume().isManaged());
            group.getOnMouseEntered().handle(null);
            assertTrue(volume().isVisible());
            assertTrue(volume().isManaged());
            volume().setValue(25);
            assertEquals(0.25, music.volume());
            assertEquals("Music volume: 25%", button("volume-button").getTooltip().getText());
            group.getOnMouseExited().handle(null);
            assertFalse(volume().isVisible());
            view.getRoot().applyCss(); view.getRoot().layout();
            assertTrue(button("volume-button").localToScene(button("volume-button").getBoundsInLocal()).getMinX()
                    > button("next").localToScene(button("next").getBoundsInLocal()).getMaxX());
            assertTrue(label("time").localToScene(label("time").getBoundsInLocal()).getMinX()
                    > button("volume-button").localToScene(button("volume-button").getBoundsInLocal()).getMaxX());
            return null;
        });
    }

    private static final class Player implements MusicService.Playback {
        MusicService.Status state = READY;
        Consumer<MusicService.Status> status = ignored -> { };
        Consumer<String> error = ignored -> { };
        java.util.function.BiConsumer<Double, Double> time = (elapsed, total) -> { };
        double sought;
        int seeks;
        public void onTime(java.util.function.BiConsumer<Double, Double> listener) { time = listener; }
        public void seek(double seconds) { sought = seconds; seeks++; }
        double volume;
        int disposals;
        void emit(MusicService.Status value) { state = value; status.accept(value); }
        public void play() { if (state != LOADING) emit(PLAYING); }
        public void pause() { if (state != LOADING) emit(PAUSED); }
        public void setVolume(double value) { volume = value; }
        public void dispose() { disposals++; }
        public MusicService.Status status() { return state; }
        public String error() { return null; }
        public void onStatus(Consumer<MusicService.Status> listener) { status = listener; }
        public void onError(Consumer<String> listener) { error = listener; }
    }
}

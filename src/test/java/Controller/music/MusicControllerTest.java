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
            assertEquals("50%", label("volume-percent").getText());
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
            assertEquals("Pause", button("play").getText());
            button("play").fire();
            assertEquals(PAUSED, music.status());
            assertEquals("Play", button("play").getText());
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
            assertEquals("81%", label("volume-percent").getText());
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
            assertEquals("Pause", button("play").getText());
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
            assertEquals("Pause", button("play").getText());
            button("play").fire();
            assertFalse(music.isPlaybackRequested());
            assertEquals("Play", button("play").getText());
            players.getLast().emit(READY);
            assertEquals("Play", button("play").getText());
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
            assertEquals(FAILED, music.status());
            assertEquals("Corrupt MP3", label("error").getText());
            assertEquals("Play", button("play").getText());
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

    private static final class Player implements MusicService.Playback {
        MusicService.Status state = READY;
        Consumer<MusicService.Status> status = ignored -> { };
        Consumer<String> error = ignored -> { };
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

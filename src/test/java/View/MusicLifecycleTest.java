package View;

import Controller.music.MusicService;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.Pane;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import javafx.beans.value.ChangeListener;

import static org.junit.jupiter.api.Assertions.*;

/** Native JavaFX checks, opt in with -Dsloth.fx.tests=true. No music is played by these tests. */
@EnabledIfSystemProperty(named = "sloth.fx.tests", matches = "true")
class MusicLifecycleTest {
    @TempDir Path folder;

    @Test
    void applicationOwnsOneSilentServiceAcrossScreenChangesAndClosesItOnStop() throws Exception {
        fx(() -> {
            var app = new LudoApp();
            var music = app.musicService();
            var scene = new Scene(new Pane());
            assertEquals(MusicService.Status.EMPTY, music.status());
            scene.setRoot(new Pane());
            assertSame(music, app.musicService());
            assertEquals(MusicService.Status.EMPTY, music.status());
            app.stop();
            app.stop();
            assertEquals(MusicService.Status.CLOSED, music.status());
            return null;
        });
    }

    @Test
    void corruptMp3CannotEscapeIntoTheGameOrPreventAppShutdown() throws Exception {
        Path invalid = Files.writeString(folder.resolve("corrupt.mp3"), "Not an MP3 file");
        var app = fx(LudoApp::new);
        var errorReported = new CompletableFuture<Void>();
        try {
            fx(() -> {
                var music = app.musicService();
                music.errorProperty().addListener((observable, oldValue, value) -> {
                    if (!value.isBlank()) errorReported.complete(null);
                });
                assertDoesNotThrow(() -> music.load(invalid));
                if (!music.error().isBlank()) errorReported.complete(null);
                return null;
            });
            errorReported.get(15, TimeUnit.SECONDS);
        } finally {
            fx(() -> { app.stop(); return null; });
        }
        assertEquals(MusicService.Status.CLOSED, app.musicService().status());
    }

    @Test
    void realMp3BackendLoadsPlaysPausesAndResumesSilentAudio() throws Exception {
        Path mp3 = silentMp3(240);
        var app = fx(LudoApp::new);
        var music = app.musicService();
        try {
            waitFor(music, MusicService.Status.READY, () -> {
                music.setVolume(0);
                assertTrue(music.load(mp3), music.error());
            });
            waitFor(music, MusicService.Status.PLAYING, () -> assertTrue(music.play()));
            waitFor(music, MusicService.Status.PAUSED, () -> assertTrue(music.pause()));
            waitFor(music, MusicService.Status.PLAYING, () -> assertTrue(music.play()));
            fx(() -> {
                assertEquals(0, music.volume());
                assertEquals(mp3, music.currentTrack());
                assertEquals("", music.error());
                return null;
            });
        } finally {
            fx(() -> { app.stop(); return null; });
        }
        assertEquals(MusicService.Status.CLOSED, music.status());
    }

    @Test
    void completedMp3CanBeStartedAgainWithAnAccuratePlayingState() throws Exception {
        Path mp3 = silentMp3(24);
        var app = fx(LudoApp::new);
        var music = app.musicService();
        try {
            waitFor(music, MusicService.Status.READY, () -> {
                music.setVolume(0);
                assertTrue(music.load(mp3), music.error());
            });
            waitFor(music, MusicService.Status.ENDED, () -> assertTrue(music.play()));
            waitFor(music, MusicService.Status.PLAYING, () -> assertTrue(music.play()));
        } finally {
            fx(() -> { app.stop(); return null; });
        }
    }

    @Test
    void playlistAdvancesAtRealEndOfMediaAndWrapsToTheFirstTrack() throws Exception {
        Path first = silentMp3(24);
        Path second = Files.copy(first, folder.resolve("second silent track.mp3"));
        var app = fx(LudoApp::new);
        var music = app.musicService();
        var secondSelected = new CompletableFuture<Void>();
        var wrapped = new CompletableFuture<Void>();
        try {
            fx(() -> {
                music.setVolume(0);
                assertEquals(2, music.addTracks(List.of(first, second)));
                music.currentIndexProperty().addListener((observable, oldValue, value) -> {
                    if (value.intValue() == 1) secondSelected.complete(null);
                    if (oldValue.intValue() == 1 && value.intValue() == 0) wrapped.complete(null);
                });
                assertTrue(music.play());
                return null;
            });
            secondSelected.get(15, TimeUnit.SECONDS);
            wrapped.get(15, TimeUnit.SECONDS);
            // Selecting an entry precedes asynchronous decoding/playback readiness.
            waitFor(music, MusicService.Status.PLAYING, () -> { });
            fx(() -> {
                assertEquals(first, music.currentTrack());
                assertEquals(MusicService.Status.PLAYING, music.status());
                assertEquals("", music.error());
                return null;
            });
        } finally {
            fx(() -> { app.stop(); return null; });
        }
    }

    /** User-provided files stay outside the repository; paths are supplied only for a local run. */
    @Test
    @EnabledIfSystemProperty(named = "sloth.music.test.first", matches = ".+")
    @EnabledIfSystemProperty(named = "sloth.music.test.second", matches = ".+")
    void providedMp3FilesLoadAndPlayInOrderAndNavigateBothWaysAtZeroVolume() throws Exception {
        Path first = Path.of(System.getProperty("sloth.music.test.first")).toAbsolutePath().normalize();
        Path second = Path.of(System.getProperty("sloth.music.test.second")).toAbsolutePath().normalize();
        assertTrue(Files.isReadable(first));
        assertTrue(Files.isReadable(second));
        var app = fx(LudoApp::new);
        var music = app.musicService();
        try {
            fx(() -> {
                music.setVolume(0);
                assertEquals(2, music.addTracks(List.of(first, second)));
                return null;
            });
            waitFor(music, MusicService.Status.PLAYING, () -> assertTrue(music.play()));
            assertEquals(first, fx(music::currentTrack));
            waitFor(music, MusicService.Status.PLAYING, () -> assertTrue(music.next()));
            assertEquals(second, fx(music::currentTrack));
            waitFor(music, MusicService.Status.PLAYING, () -> assertTrue(music.previous()));
            assertEquals(first, fx(music::currentTrack));
            waitFor(music, MusicService.Status.PLAYING, () -> assertTrue(music.previous()));
            assertEquals(second, fx(music::currentTrack));
            waitFor(music, MusicService.Status.PAUSED, () -> assertTrue(music.pause()));
            waitFor(music, MusicService.Status.READY, () -> assertTrue(music.next()));
            fx(() -> {
                assertEquals(first, music.currentTrack());
                assertEquals(0, music.volume());
                assertEquals("", music.error());
                return null;
            });
        } finally {
            fx(() -> { app.stop(); return null; });
        }
    }

    private Path silentMp3(int frames) throws Exception {
        // MPEG-1 Layer III frames with zero spectral data: silence, not a song or a recording.
        // No external music, sound device volume changes or copyrighted fixtures are needed.
        byte[] audio = new byte[417 * frames];
        for (int i = 0; i < audio.length; i += 417) {
            audio[i] = (byte) 0xff;
            audio[i + 1] = (byte) 0xfb;
            audio[i + 2] = (byte) 0x90;
        }
        return Files.write(folder.resolve("בדיקת שמע עם רווחים.mp3"), audio);
    }

    private static void waitFor(MusicService music, MusicService.Status expected, Runnable action)
            throws Exception {
        var reached = new CompletableFuture<Void>();
        ChangeListener<MusicService.Status> listener = (observable, oldValue, value) -> {
            if (value == expected) reached.complete(null);
            if (value == MusicService.Status.FAILED) {
                reached.completeExceptionally(new AssertionError(music.error()));
            }
        };
        try {
            fx(() -> {
                music.statusProperty().addListener(listener);
                action.run();
                if (music.status() == expected) reached.complete(null);
                return null;
            });
            reached.get(15, TimeUnit.SECONDS);
        } finally {
            fx(() -> { music.statusProperty().removeListener(listener); return null; });
        }
    }

    private static <T> T fx(Supplier<T> action) throws Exception {
        var started = new CompletableFuture<Void>();
        try {
            Platform.startup(() -> {
                Platform.setImplicitExit(false);
                started.complete(null);
            });
        } catch (IllegalStateException alreadyStarted) {
            Platform.runLater(() -> started.complete(null));
        }
        started.get(15, TimeUnit.SECONDS);
        var result = new CompletableFuture<T>();
        Platform.runLater(() -> {
            try { result.complete(action.get()); }
            catch (Throwable failure) { result.completeExceptionally(failure); }
        });
        return result.get(15, TimeUnit.SECONDS);
    }
}

package Controller.music;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static testsupport.MusicFxTestSupport.fx;
import static testsupport.MusicFxTestSupport.waitFor;

/** Exercises native MP3 timing and actual backend seeks, with player volume fixed at zero. */
@EnabledIfSystemProperty(named = "sloth.fx.tests", matches = "true")
@EnabledIfSystemProperty(named = "sloth.music.test.first", matches = ".+")
class JavaFxMusicPlayerTest {
    @TempDir Path folder;

    @Test void realMp3ReportsDurationAndSeeksForwardAndBackwardWithoutUnpausing() throws Exception {
        // User-provided fixture stays outside source control and distribution artifacts.
        Path song = Files.copy(Path.of(System.getProperty("sloth.music.test.first")),
                folder.resolve("seek-fixture.mp3"));
        var elapsed = new AtomicReference<>(0.0);
        var total = new AtomicReference<>(0.0);
        JavaFxMusicPlayer player = fx(() -> {
            var backend = new JavaFxMusicPlayer(song);
            backend.setVolume(0);
            backend.onError(message -> { });
            backend.onStatus(status -> { });
            backend.onTime((position, duration) -> { elapsed.set(position); total.set(duration); });
            return backend;
        });
        try {
            waitFor(() -> player.status() == MusicService.Status.READY && total.get() > 20);
            fx(() -> { player.play(); return null; });
            waitFor(() -> player.status() == MusicService.Status.PLAYING && elapsed.get() > 0);
            fx(() -> { player.pause(); return null; });
            waitFor(() -> player.status() == MusicService.Status.PAUSED);
            fx(() -> { player.seek(12); return null; });
            waitFor(() -> Math.abs(elapsed.get() - 12) < 0.5);
            assertEquals(MusicService.Status.PAUSED, fx(player::status));
            fx(() -> { player.seek(2); return null; });
            waitFor(() -> Math.abs(elapsed.get() - 2) < 0.5);
            assertEquals(MusicService.Status.PAUSED, fx(player::status));
            fx(() -> { player.play(); return null; });
            waitFor(() -> player.status() == MusicService.Status.PLAYING);
            fx(() -> { player.seek(8); return null; });
            waitFor(() -> elapsed.get() >= 7.5 && elapsed.get() < 10);
            assertEquals(MusicService.Status.PLAYING, fx(player::status));
        } finally {
            fx(() -> { player.dispose(); return null; });
        }
    }
}

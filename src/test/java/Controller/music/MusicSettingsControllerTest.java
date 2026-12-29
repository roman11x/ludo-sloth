package Controller.music;

import Model.music.MusicSettingsFile;

import View.music.MusicPlayerView;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.ListView;
import javafx.scene.control.Slider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import static Controller.music.MusicService.Status.*;
import static org.junit.jupiter.api.Assertions.*;
import static testsupport.MusicFxTestSupport.fx;
import static testsupport.MusicFxTestSupport.waitFor;

/** Real disk and JavaFX coordination with silent fake playback; user preferences are never touched. */
@EnabledIfSystemProperty(named = "sloth.fx.tests", matches = "true")
class MusicSettingsControllerTest {
    @TempDir Path folder;
    private Path first, second;
    private final List<Rig> rigs = new ArrayList<>();
    private final List<MusicController> views = new ArrayList<>();
    private final List<Player> players = new ArrayList<>();
    private record Rig(MusicService music, MusicSettingsController settings) { }

    @BeforeEach void prepare() throws Exception {
        first = Files.writeString(folder.resolve("سبع أرواح.mp3"), "placeholder");
        second = Files.writeString(folder.resolve("שיר שני.mp3"), "placeholder");
    }

    private MusicSettingsFile file() { return new MusicSettingsFile(folder.resolve("music/settings.properties")); }
    private MusicSettingsFile.Settings data(List<Path> tracks, double volume) {
        return new MusicSettingsFile.Settings(tracks, volume);
    }
    private ExecutorService worker() {
        return Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, "test music settings");
            thread.setDaemon(true);
            return thread;
        });
    }
    private Rig open() throws Exception { return open(file()::load, file()::save, worker()); }
    private Rig open(Supplier<MusicSettingsFile.LoadResult> read,
                     Function<MusicSettingsFile.Settings, MusicSettingsFile.SaveResult> write,
                     ExecutorService io) throws Exception {
        return fx(() -> {
            var music = new MusicService(path -> {
                var player = new Player();
                players.add(player);
                return player;
            }, () -> assertTrue(Platform.isFxApplicationThread()));
            var settings = new MusicSettingsController(music, read, write, io, Platform::runLater);
            Rig rig = new Rig(music, settings);
            rigs.add(rig);
            return rig;
        });
    }

    @AfterEach void closeAll() throws Exception {
        fx(() -> {
            views.forEach(MusicController::close);
            for (Rig rig : rigs) {
                rig.settings().close();
                rig.music().close();
            }
            return null;
        });
    }

    @Test void startupRestoresPlaylistAndVolumeWithoutAutoplayOrRewritingTheFile() throws Exception {
        var expected = data(List.of(first, second), 0.23);
        assertTrue(file().save(expected).saved());
        byte[] before = Files.readAllBytes(folder.resolve("music/settings.properties"));
        AtomicInteger writes = new AtomicInteger();
        var rig = open(file()::load, snapshot -> { writes.incrementAndGet(); return file().save(snapshot); }, worker());
        waitFor(rig.settings()::isLoaded);
        fx(() -> {
            assertEquals(expected.tracks(), rig.music().tracks());
            assertEquals(expected.volume(), rig.music().volume());
            assertEquals(EMPTY, rig.music().status());
            assertFalse(rig.music().isPlaybackRequested());
            assertTrue(players.isEmpty());
            return null;
        });
        fx(() -> { rig.settings().close(); return null; });
        assertEquals(0, writes.get(), "Restoration and a clean close must not autosave defaults");
        assertArrayEquals(before, Files.readAllBytes(folder.resolve("music/settings.properties")));
    }

    @Test void rapidVolumeChangesAreCoalescedAndAllIoRunsOffJavaFx() throws Exception {
        AtomicInteger writes = new AtomicInteger();
        AtomicBoolean ioOnFx = new AtomicBoolean();
        var rig = open(() -> {
            ioOnFx.set(Platform.isFxApplicationThread());
            return file().load();
        }, snapshot -> {
            if (Platform.isFxApplicationThread()) ioOnFx.set(true);
            writes.incrementAndGet();
            return file().save(snapshot);
        }, worker());
        waitFor(rig.settings()::isLoaded);
        fx(() -> {
            rig.music().addTracks(List.of(first, second));
            for (int value = 1; value <= 9; value++) rig.music().setVolume(value / 10.0);
            return null;
        });
        awaitSaved(data(List.of(first, second), 0.9));
        assertEquals(1, writes.get());
        assertFalse(ioOnFx.get());
    }

    @Test void immediateCloseFlushesPendingEditsAndANewSessionRestoresThem() throws Exception {
        var rig = open();
        waitFor(rig.settings()::isLoaded);
        fx(() -> {
            rig.music().addTracks(List.of(second, first));
            rig.music().setVolume(0.38);
            rig.settings().close(); // Before the 250-ms debounce fires.
            rig.music().close();
            return null;
        });
        assertEquals(data(List.of(second, first), 0.38), file().load().settings());
        var next = open();
        waitFor(next.settings()::isLoaded);
        fx(() -> {
            assertEquals(List.of(second, first), next.music().tracks());
            assertEquals(0.38, next.music().volume());
            assertEquals(EMPTY, next.music().status());
            return null;
        });
    }

    @Test void corruptStartupDataIsBackedUpBeforeTheUserMakesAChange() throws Exception {
        Path path = folder.resolve("music/settings.properties");
        Files.createDirectories(path.getParent());
        Files.writeString(path, "corrupt settings");
        var rig = open();
        waitFor(rig.settings()::isLoaded);
        assertFalse(fx(rig.settings()::error).isBlank());
        assertEquals("corrupt settings", Files.readString(path));
        fx(() -> { rig.music().setVolume(0.4); return null; });
        awaitSaved(data(List.of(), 0.4));
        try (var files = Files.list(path.getParent())) {
            var backups = files.filter(p -> p.getFileName().toString().startsWith("settings-corrupt-")).toList();
            assertEquals(1, backups.size()); assertEquals("corrupt settings", Files.readString(backups.getFirst()));
        }
        waitFor(() -> rig.settings().error().isEmpty());
    }

    @Test void temporarilyMissingAudioPathsRemainInTheRestoredMetadata() throws Exception {
        Path missing = folder.resolve("missing.mp3");
        assertTrue(file().save(data(List.of(missing, first), 0.7)).saved());
        var rig = open();
        waitFor(rig.settings()::isLoaded);
        fx(() -> {
            assertEquals(List.of(missing, first), rig.music().tracks());
            assertTrue(players.isEmpty());
            rig.music().setVolume(0.6);
            return null;
        });
        awaitSaved(data(List.of(missing, first), 0.6));
        assertFalse(Files.exists(missing));
    }

    @Test void earlyEditsAreMergedWithLoadedSettingsWithoutInterruptingPlayback() throws Exception {
        assertTrue(file().save(data(List.of(first), 0.2)).saved());
        CountDownLatch started = new CountDownLatch(1), release = new CountDownLatch(1);
        var rig = open(() -> {
            started.countDown();
            await(release);
            return file().load();
        }, file()::save, worker());
        assertTrue(started.await(5, TimeUnit.SECONDS));
        fx(() -> {
            rig.music().addTracks(List.of(second));
            rig.music().setVolume(0.8);
            assertTrue(rig.music().play());
            assertFalse(rig.settings().isLoaded());
            return null;
        });
        release.countDown();
        waitFor(rig.settings()::isLoaded);
        fx(() -> {
            assertEquals(List.of(first, second), rig.music().tracks());
            assertEquals(0.8, rig.music().volume());
            assertEquals(second, rig.music().currentTrack());
            assertEquals(1, rig.music().currentIndex());
            assertEquals(PLAYING, rig.music().status());
            assertEquals(1, players.size());
            assertEquals(0, players.getFirst().disposals);
            return null;
        });
        awaitSaved(data(List.of(first, second), 0.8));
    }

    @Test void aPlaylistEditBeforeLoadingDoesNotResetThePreviouslySavedVolume() throws Exception {
        assertTrue(file().save(data(List.of(first), 0.27)).saved());
        CountDownLatch started = new CountDownLatch(1), release = new CountDownLatch(1);
        var rig = open(() -> { started.countDown(); await(release); return file().load(); }, file()::save, worker());
        assertTrue(started.await(5, TimeUnit.SECONDS));
        fx(() -> { rig.music().addTracks(List.of(second)); return null; });
        release.countDown();
        waitFor(rig.settings()::isLoaded);
        awaitSaved(data(List.of(first, second), 0.27));
    }

    @Test void aLateOlderSaveCannotOverwriteTheLatestVolume() throws Exception {
        CountDownLatch writing = new CountDownLatch(1), release = new CountDownLatch(1);
        AtomicInteger calls = new AtomicInteger();
        var rig = open(file()::load, snapshot -> {
            if (calls.incrementAndGet() == 1) { writing.countDown(); await(release); }
            return file().save(snapshot);
        }, worker());
        waitFor(rig.settings()::isLoaded);
        fx(() -> { rig.music().setVolume(0.3); return null; });
        assertTrue(writing.await(5, TimeUnit.SECONDS));
        fx(() -> { rig.music().setVolume(0.9); return null; });
        release.countDown();
        awaitSaved(data(List.of(), 0.9));
        waitFor(() -> rig.settings().error().isEmpty());
    }

    @Test void closeBeforeLoadCompletesMergesAndFlushesEarlyEditsWithoutWaitingForUiCallbacks() throws Exception {
        assertTrue(file().save(data(List.of(first), 0.29)).saved());
        CountDownLatch started = new CountDownLatch(1), release = new CountDownLatch(1);
        var rig = open(() -> { started.countDown(); await(release); return file().load(); }, file()::save, worker());
        assertTrue(started.await(5, TimeUnit.SECONDS));
        fx(() -> {
            rig.music().addTracks(List.of(second));
            rig.music().setVolume(0.71);
            return null;
        });
        var closed = new CompletableFuture<Void>();
        Platform.runLater(() -> {
            try { rig.settings().close(); closed.complete(null); }
            catch (Throwable failure) { closed.completeExceptionally(failure); }
        });
        release.countDown();
        closed.get(5, TimeUnit.SECONDS);
        assertEquals(data(List.of(first, second), 0.71), file().load().settings());
    }

    @Test void aLoadResultArrivingAfterCloseDoesNotRepopulateOrChangeTheService() throws Exception {
        CountDownLatch started = new CountDownLatch(1), release = new CountDownLatch(1);
        var rig = open(() -> {
            started.countDown(); await(release);
            return new MusicSettingsFile.LoadResult(data(List.of(first), 0.12), "");
        }, file()::save, worker());
        assertTrue(started.await(5, TimeUnit.SECONDS));
        var closed = new CompletableFuture<Void>();
        Platform.runLater(() -> { rig.settings().close(); closed.complete(null); });
        release.countDown();
        closed.get(5, TimeUnit.SECONDS);
        fx(() -> {
            assertTrue(rig.music().tracks().isEmpty());
            assertEquals(0.5, rig.music().volume());
            assertEquals(EMPTY, rig.music().status());
            return null;
        });
        assertFalse(Files.exists(folder.resolve("music/settings.properties")));
    }

    @Test void rejectedStorageTasksAreReportedWithoutEscapingIntoTheUi() throws Exception {
        ExecutorService stopped = worker();
        stopped.shutdown();
        var rig = open(file()::load, file()::save, stopped);
        assertTrue(fx(rig.settings()::isLoaded));
        assertFalse(fx(rig.settings()::error).isBlank());
        fx(() -> { rig.music().setVolume(0.33); return null; });
        waitFor(() -> rig.settings().error().contains("Could not save"));
        assertEquals(0.33, fx(rig.music()::volume));
    }

    @Test void uiAddAndVolumeChangesAreRestoredIntoANewMusicBarOnTheNextSession() throws Exception {
        var firstRun = open();
        var view = fx(() -> {
            var player = new MusicPlayerView();
            views.add(new MusicController(firstRun.music(), player, owner -> List.of(first, second), firstRun.settings()));
            return player;
        });
        waitFor(firstRun.settings()::isLoaded);
        fx(() -> {
            ((Button) view.getRoot().lookup("#music-add")).fire();
            ((Slider) view.getRoot().lookup("#music-volume")).setValue(32);
            return null;
        });
        awaitSaved(data(List.of(first, second), 0.32));
        fx(() -> { views.getFirst().close(); firstRun.settings().close(); firstRun.music().close(); return null; });
        var nextRun = open();
        var nextView = fx(() -> {
            var player = new MusicPlayerView();
            views.add(new MusicController(nextRun.music(), player, nextRun.settings()));
            return player;
        });
        waitFor(nextRun.settings()::isLoaded);
        fx(() -> {
            assertEquals(32, ((Slider) nextView.getRoot().lookup("#music-volume")).getValue());
            assertEquals(List.of(first, second), ((ListView<?>) nextView.getRoot().lookup("#music-playlist")).getItems());
            assertEquals("", ((Button) nextView.getRoot().lookup("#music-play")).getText());
            assertEquals("Play music", ((Button) nextView.getRoot().lookup("#music-play")).getAccessibleText());
            assertFalse(nextRun.music().isPlaybackRequested());
            assertTrue(players.isEmpty());
            return null;
        });
    }

    private void awaitSaved(MusicSettingsFile.Settings expected) throws Exception {
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < until) {
            var result = file().load(); // Test thread only, never the JavaFX thread.
            if (result.succeeded() && result.settings().equals(expected)) return;
            Thread.sleep(20);
        }
        fail("Settings were not persisted: " + file().load());
    }

    private static void await(CountDownLatch latch) {
        try { if (!latch.await(8, TimeUnit.SECONDS)) throw new IllegalStateException("Storage was never released"); }
        catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); throw new IllegalStateException(interrupted); }
    }

    private static final class Player implements MusicService.Playback {
        MusicService.Status state = READY;
        Consumer<MusicService.Status> status = ignored -> { };
        int disposals;
        public void play() { state = PLAYING; status.accept(state); }
        public void pause() { state = PAUSED; status.accept(state); }
        public void setVolume(double value) { }
        public void dispose() { disposals++; }
        public MusicService.Status status() { return state; }
        public String error() { return null; }
        public void onStatus(Consumer<MusicService.Status> listener) { status = listener; }
        public void onError(Consumer<String> listener) { }
    }
}

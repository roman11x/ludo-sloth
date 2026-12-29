package Controller.music;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static Controller.music.MusicService.Status.*;
import static org.junit.jupiter.api.Assertions.*;

/** Service behavior without opening a native player, emitting sound or depending on a codec. */
class MusicServiceTest {
    @TempDir Path folder;
    private Path track;
    private final List<FakePlayback> players = new ArrayList<>();
    private MusicService music;

    @BeforeEach
    void setUp() throws Exception {
        // Not real audio; decoding is the adapter's responsibility, not this fake's.
        track = Files.writeString(folder.resolve("track with spaces.MP3"), "test placeholder");
        music = new MusicService(file -> {
            assertEquals(track.toAbsolutePath().normalize(), file);
            var player = new FakePlayback();
            players.add(player);
            return player;
        }, () -> { });
    }

    @Test
    void constructionDoesNotCreateAPlayerOrStartAudio() {
        assertTrue(players.isEmpty());
        assertEquals(EMPTY, music.status());
        assertNull(music.currentTrack());
        assertEquals("", music.error());
        assertEquals(0.5, music.volume());
        assertFalse(music.play());
        assertFalse(music.pause());
    }

    @Test
    void loadingSelectsLocalMp3WithoutAutoplay() {
        assertTrue(music.load(track));
        assertEquals(track, music.currentTrack());
        assertEquals(READY, music.status());
        assertEquals(0, players.getFirst().plays);
        assertEquals(0.5, players.getFirst().volume);
    }

    @Test
    void pauseAndResumeReuseTheSamePlayer() {
        music.load(track);
        assertTrue(music.play());
        assertEquals(PLAYING, music.status());
        assertTrue(music.pause());
        assertEquals(PAUSED, music.status());
        assertTrue(music.play());
        assertEquals(PLAYING, music.status());
        assertEquals(1, players.size());
        assertEquals(2, players.getFirst().plays);
        assertEquals(1, players.getFirst().pauses);
    }

    @Test
    void volumeCanBeSetBeforeLoadingAndSurvivesReplacingTheTrack() {
        music.setVolume(0.2);
        music.load(track);
        assertEquals(0.2, players.getFirst().volume);
        music.setVolume(0.7);
        assertEquals(0.7, players.getFirst().volume);
        music.load(track);
        assertEquals(0.7, players.getLast().volume);
        assertEquals(1, players.getFirst().disposals);
    }

    @Test
    void volumeAcceptsBothBoundsAndRejectsNonFiniteAndOutOfRangeValues() {
        music.load(track);
        music.setVolume(0);
        assertEquals(0, players.getFirst().volume);
        music.setVolume(1);
        assertEquals(1, players.getFirst().volume);
        for (double invalid : new double[]{-0.1, 1.1, Double.NaN, Double.POSITIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class, () -> music.setVolume(invalid));
            assertEquals(1, music.volume());
            assertEquals(1, players.getFirst().volume);
        }
    }

    @Test
    void invalidPathsDoNotCreateAPlayer() throws Exception {
        Path wrongExtension = Files.writeString(folder.resolve("not-mp3.wav"), "placeholder");
        for (Path invalid : new Path[]{null, folder, folder.getRoot(), wrongExtension, folder.resolve("missing.mp3")}) {
            assertFalse(music.load(invalid));
            assertFalse(music.error().isBlank());
        }
        assertTrue(players.isEmpty());
        assertEquals(EMPTY, music.status());
    }

    @Test
    void invalidSelectionDoesNotInterruptTheCurrentTrack() {
        music.load(track);
        music.play();
        assertFalse(music.load(folder.resolve("missing.mp3")));
        assertEquals(PLAYING, music.status());
        assertEquals(track, music.currentTrack());
        assertEquals(0, players.getFirst().disposals);
    }

    @Test
    void synchronousBackendFailureIsNonFatalAndRetainsTheOldPlayer() {
        var old = new FakePlayback();
        int[] calls = {0};
        var service = new MusicService(file -> {
            if (calls[0]++ == 0) return old;
            throw new IllegalArgumentException("Unsupported audio");
        }, () -> { });
        service.load(track);
        service.play();
        assertFalse(service.load(track));
        assertEquals(PLAYING, service.status());
        assertTrue(service.error().contains("Unsupported audio"));
        assertEquals(0, old.disposals);
        service.close();
    }

    @Test
    void unavailableNativeLibraryIsReportedInsteadOfCrashing() {
        var service = new MusicService(file -> { throw new UnsatisfiedLinkError("Audio unavailable"); }, () -> { });
        assertFalse(service.load(track));
        assertTrue(service.error().contains("Audio unavailable"));
        assertEquals(EMPTY, service.status());
        assertDoesNotThrow(service::close);
    }

    @Test
    void asynchronousDecodeFailureReleasesThePlayerAndAllowsRecovery() {
        music.load(track);
        FakePlayback failed = players.getFirst();
        failed.errorListener.accept("Corrupt MP3");
        assertEquals(FAILED, music.status());
        assertEquals("Corrupt MP3", music.error());
        assertEquals(1, failed.disposals);
        assertFalse(music.play());
        assertTrue(music.load(track));
        assertEquals(READY, music.status());
        assertEquals("", music.error());
    }

    @Test
    void errorsThatPredateCallbackRegistrationAreNotLost() {
        var player = new FakePlayback();
        player.initialError = "Early media error";
        var service = new MusicService(file -> player, () -> { });
        assertFalse(service.load(track));
        assertEquals(FAILED, service.status());
        assertEquals("Early media error", service.error());
        assertEquals(1, player.disposals);
    }

    @Test
    void loadingAndReadyNotificationsReflectTheAsynchronousPlayerState() {
        var player = new FakePlayback();
        player.state = LOADING;
        var service = new MusicService(file -> player, () -> { });
        assertTrue(service.load(track));
        assertEquals(LOADING, service.status());
        player.emit(READY);
        assertEquals(READY, service.status());
        service.close();
    }

    @Test
    void endOfTrackIsObservableAndCanBePlayedAgain() {
        music.load(track);
        music.play();
        players.getFirst().emit(ENDED);
        assertEquals(ENDED, music.status());
        assertTrue(music.play());
        assertEquals(PLAYING, music.status());
    }

    @Test
    void staleCallbacksCannotAffectAReplacementPlayer() {
        music.load(track);
        FakePlayback old = players.getFirst();
        music.load(track);
        music.play();
        old.emit(PAUSED);
        old.errorListener.accept("Stale error");
        assertEquals(PLAYING, music.status());
        assertEquals("", music.error());
        assertEquals(0, players.getLast().disposals);
    }

    @Test
    void playbackFailureIsReportedAndReleasesResources() {
        music.load(track);
        players.getFirst().failOnPlay = true;
        assertFalse(music.play());
        assertEquals(FAILED, music.status());
        assertEquals(1, players.getFirst().disposals);
        assertTrue(music.error().contains("Playback failed"));
    }

    @Test
    void closeReleasesResourcesExactlyOnceAndIgnoresLateCallbacks() {
        music.load(track);
        FakePlayback old = players.getFirst();
        music.play();
        music.close();
        music.close();
        old.emit(PLAYING);
        old.errorListener.accept("Late error");
        assertEquals(CLOSED, music.status());
        assertNull(music.currentTrack());
        assertEquals(1, old.disposals);
        assertThrows(IllegalStateException.class, () -> music.load(track));
        assertThrows(IllegalStateException.class, music::play);
        assertThrows(IllegalStateException.class, music::pause);
        assertThrows(IllegalStateException.class, () -> music.setVolume(1));
    }

    @Test
    void closeWithoutAnyTrackDoesNotOpenTheBackend() {
        music.close();
        assertEquals(CLOSED, music.status());
        assertTrue(players.isEmpty());
    }

    @Test
    void cleanupFailureCannotPreventShutdown() {
        music.load(track);
        players.getFirst().failOnDispose = true;
        assertDoesNotThrow(music::close);
        assertEquals(CLOSED, music.status());
        assertTrue(music.error().contains("Dispose failed"));
    }

    @Test
    void allMutationsCheckTheApplicationThreadBeforeTouchingTheBackend() {
        var service = new MusicService(file -> { fail("Must not create a player"); return null; },
                () -> { throw new IllegalStateException("Wrong thread"); });
        assertThrows(IllegalStateException.class, () -> service.load(track));
        assertThrows(IllegalStateException.class, service::play);
        assertThrows(IllegalStateException.class, service::pause);
        assertThrows(IllegalStateException.class, () -> service.setVolume(0.1));
        assertThrows(IllegalStateException.class, service::close);
    }

    @Test void timingAndSeekingClampToTheSongWithoutChangingPlaybackState() {
        assertFalse(music.seek(12));
        music.load(track);
        FakePlayback backend = players.getFirst();
        backend.time.accept(15.0, 120.0);
        assertEquals(120, music.duration());
        assertEquals(15, music.position());
        music.play();
        assertTrue(music.seek(90));
        assertEquals(90, backend.sought);
        assertEquals(PLAYING, music.status());
        assertTrue(music.isPlaybackRequested());
        music.pause();
        assertTrue(music.seek(20));
        assertEquals(20, music.position());
        assertEquals(PAUSED, music.status());
        assertFalse(music.isPlaybackRequested());
        assertTrue(music.seek(-50));
        assertEquals(0, backend.sought);
        assertTrue(music.seek(1000));
        assertEquals(120, backend.sought);
        assertFalse(music.seek(Double.NaN));
        assertFalse(music.seek(Double.POSITIVE_INFINITY));
    }

    @Test void switchingAndClosingResetTimeAndIgnoreOldCallbacks() throws Exception {
        music.load(track);
        FakePlayback old = players.getFirst();
        old.time.accept(30.0, 180.0);
        // Replacing the backend for the same song must also discard the old timing callback.
        music.load(track);
        assertEquals(0, music.position());
        assertEquals(0, music.duration());
        old.time.accept(99.0, 180.0);
        assertEquals(0, music.duration());
        FakePlayback current = players.getLast();
        current.time.accept(12.0, 60.0);
        music.close();
        current.time.accept(40.0, 60.0);
        assertEquals(0, music.duration());
        assertEquals(0, music.position());
        assertThrows(IllegalStateException.class, () -> music.seek(5));
    }

    @Test void unknownDurationAndSeekFailureStayNonfatal() {
        music.load(track);
        FakePlayback backend = players.getFirst();
        backend.time.accept(Double.NaN, Double.POSITIVE_INFINITY);
        assertEquals(0, music.duration());
        assertFalse(music.seek(2));
        backend.time.accept(2.0, 60.0);
        music.play();
        backend.failOnSeek = true;
        assertFalse(music.seek(12));
        assertEquals(PLAYING, music.status());
        assertEquals(2, music.position());
        assertTrue(music.error().contains("Seek failed"));
        assertEquals(0, backend.disposals);
    }

    private static final class FakePlayback implements MusicService.Playback {
        MusicService.Status state = READY;
        Consumer<MusicService.Status> stateListener = ignored -> { };
        Consumer<String> errorListener = ignored -> { };
        String initialError;
        int plays, pauses, disposals;
        java.util.function.BiConsumer<Double, Double> time = (elapsed, total) -> { };
        double sought;
        boolean failOnSeek;
        public void onTime(java.util.function.BiConsumer<Double, Double> listener) { time = listener; }
        public void seek(double seconds) {
            if (failOnSeek) throw new IllegalStateException("Seek failed");
            sought = seconds;
        }
        double volume;
        boolean failOnPlay, failOnDispose;

        void emit(MusicService.Status value) { state = value; stateListener.accept(value); }
        public void play() {
            if (failOnPlay) throw new IllegalStateException("Playback failed");
            plays++;
            emit(PLAYING);
        }
        public void pause() { pauses++; emit(PAUSED); }
        public void setVolume(double value) { volume = value; }
        public void dispose() {
            disposals++;
            if (failOnDispose) throw new IllegalStateException("Dispose failed");
        }
        public MusicService.Status status() { return state; }
        public String error() { return initialError; }
        public void onStatus(Consumer<MusicService.Status> listener) { stateListener = listener; }
        public void onError(Consumer<String> listener) { errorListener = listener; }
    }
}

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

class MusicPlaylistTest {
    @TempDir Path folder;
    private Path first, second, third;
    private final List<Player> players = new ArrayList<>();
    private MusicService music;

    @BeforeEach
    void setUp() throws Exception {
        first = Files.writeString(folder.resolve("سبع أرواح.mp3"), "test placeholder");
        second = Files.writeString(folder.resolve("שיר שני.MP3"), "test placeholder");
        third = Files.writeString(folder.resolve("third.mp3"), "test placeholder");
        music = new MusicService(file -> {
            Player player = new Player(file);
            players.add(player);
            return player;
        }, () -> { });
    }

    @Test
    void addingTracksKeepsOrderWithoutOpeningAudioOrAutoplaying() {
        assertEquals(2, music.addTracks(List.of(first, second)));
        assertEquals(List.of(first, second), music.tracks());
        assertEquals(-1, music.currentIndex());
        assertNull(music.currentTrack());
        assertEquals(EMPTY, music.status());
        assertTrue(players.isEmpty());
    }

    @Test
    void normalizedDuplicatesAreIgnoredAndCallersCannotMutateTheList() throws Exception {
        Files.createDirectory(folder.resolve("sub"));
        assertEquals(2, music.addTracks(List.of(first, first, folder.resolve("sub/../" + first.getFileName()), second)));
        assertEquals(0, music.addTracks(List.of(first, second)));
        assertThrows(UnsupportedOperationException.class, () -> music.tracks().clear());
        assertThrows(UnsupportedOperationException.class, () -> music.tracks().add(third));
        assertEquals(List.of(first, second), music.tracks());
    }

    @Test
    void invalidEntriesAreRejectedWithoutDiscardingValidOnes() throws Exception {
        Path wav = Files.writeString(folder.resolve("wrong.wav"), "test placeholder");
        assertEquals(2, music.addTracks(List.of(first, folder.resolve("missing.mp3"), wav, second)));
        assertEquals(List.of(first, second), music.tracks());
        assertTrue(players.isEmpty());
    }

    @Test
    void pressingPlaySelectsAndStartsTheFirstEntry() {
        music.addTracks(List.of(first, second));
        assertTrue(music.play());
        assertEquals(first, music.currentTrack());
        assertEquals(0, music.currentIndex());
        assertEquals(PLAYING, music.status());
    }

    @Test
    void nextAndPreviousWrapInBothDirectionsDuringPlayback() {
        music.addTracks(List.of(first, second));
        music.play();
        assertTrue(music.next());
        assertEquals(second, music.currentTrack());
        assertEquals(1, music.currentIndex());
        assertEquals(PLAYING, music.status());
        assertTrue(music.next());
        assertEquals(first, music.currentTrack());
        assertTrue(music.previous());
        assertEquals(second, music.currentTrack());
        assertTrue(music.previous());
        assertEquals(first, music.currentTrack());
        assertEquals(PLAYING, music.status());
        for (Player old : players.subList(0, players.size() - 1)) assertEquals(1, old.disposals);
    }

    @Test
    void pausedNavigationDoesNotStartAudio() {
        music.addTracks(List.of(first, second));
        music.play();
        music.pause();
        music.next();
        assertEquals(second, music.currentTrack());
        assertEquals(READY, music.status());
        assertEquals(0, players.getLast().plays);
        music.previous();
        assertEquals(first, music.currentTrack());
        assertEquals(0, players.getLast().plays);
        music.play();
        assertEquals(PLAYING, music.status());
    }

    @Test
    void naturalEndAutomaticallyStartsTheNextEntryAndWraps() {
        music.addTracks(List.of(first, second));
        music.play();
        players.getLast().emit(ENDED);
        assertEquals(second, music.currentTrack());
        assertEquals(PLAYING, music.status());
        players.getLast().emit(ENDED);
        assertEquals(first, music.currentTrack());
        assertEquals(PLAYING, music.status());
    }

    @Test
    void singleEntryLoopsWithoutLeakingTheOldPlayer() {
        music.addTracks(List.of(first));
        music.play();
        Player old = players.getLast();
        old.emit(ENDED);
        assertEquals(first, music.currentTrack());
        assertEquals(0, music.currentIndex());
        assertEquals(PLAYING, music.status());
        assertEquals(1, old.disposals);
        assertEquals(2, players.size());
    }

    @Test
    void volumeIsPreservedAcrossManualAndAutomaticTransitions() {
        music.addTracks(List.of(first, second));
        music.setVolume(0.23);
        music.play();
        music.next();
        players.getLast().emit(ENDED);
        assertEquals(0.23, music.volume());
        for (Player player : players) assertEquals(0.23, player.volume);
    }

    @Test
    void emptyNavigationDoesNothingAndPreviousInitiallySelectsTheLastEntry() {
        assertFalse(music.next());
        assertFalse(music.previous());
        assertTrue(players.isEmpty());
        music.addTracks(List.of(first, second));
        assertTrue(music.previous());
        assertEquals(second, music.currentTrack());
        assertEquals(READY, music.status());
        assertEquals(0, players.getLast().plays);
    }

    @Test
    void deletedEntryIsSkippedOnAutomaticAdvance() throws Exception {
        music.addTracks(List.of(first, second, third));
        music.play();
        Files.delete(second);
        players.getLast().emit(ENDED);
        assertEquals(third, music.currentTrack());
        assertEquals(2, music.currentIndex());
        assertEquals(PLAYING, music.status());
    }

    @Test
    void allDeletedEntriesDoNotCauseAnEndlessLoop() throws Exception {
        music.addTracks(List.of(first, second));
        music.play();
        Files.delete(first);
        Files.delete(second);
        players.getLast().emit(ENDED);
        assertEquals(ENDED, music.status());
        assertFalse(music.next());
        assertEquals(1, players.size());
        assertFalse(music.error().isBlank());
    }

    @Test
    void lateEndFromAnOldPlayerCannotSkipAnotherTrack() {
        music.addTracks(List.of(first, second, third));
        music.play();
        Player old = players.getLast();
        music.next();
        old.emit(ENDED);
        old.error.accept("Old error");
        assertEquals(second, music.currentTrack());
        assertEquals(2, players.size());
        assertEquals("", music.error());
    }

    @Test
    void asynchronousFailureAutomaticallyAdvancesToTheNextTrack() {
        music.addTracks(List.of(first, second));
        music.play();
        players.getLast().error.accept("Decode error");
        assertEquals(second, music.currentTrack());
        assertEquals(PLAYING, music.status());
        assertEquals(2, players.size());
        assertEquals(1, players.getFirst().disposals);
    }

    @Test
    void addingTracksDuringPlaybackDoesNotInterruptIt() {
        music.load(first);
        music.play();
        assertEquals(2, music.addTracks(List.of(first, second)));
        assertEquals(0, music.currentIndex());
        assertEquals(1, players.size());
        assertEquals(PLAYING, music.status());
        assertEquals(0, players.getFirst().disposals);
    }

    @Test
    void closingPreventsLateEndFromRestartingThePlaylist() {
        music.addTracks(List.of(first, second));
        music.play();
        Player old = players.getLast();
        music.close();
        old.emit(ENDED);
        assertEquals(CLOSED, music.status());
        assertEquals(-1, music.currentIndex());
        assertEquals(1, players.size());
        assertThrows(IllegalStateException.class, music::next);
        assertThrows(IllegalStateException.class, music::previous);
        assertThrows(IllegalStateException.class, () -> music.addTracks(List.of(first)));
    }

    @Test
    void aPendingPlayRequestSurvivesNavigationBeforeThePlayerIsReady() {
        music.addTracks(List.of(first, second));
        music.play();
        players.getLast().emit(LOADING);
        music.next();
        assertEquals(second, music.currentTrack());
        assertEquals(1, players.getLast().plays);
    }

    @Test void synchronousFailureDuringNavigationKeepsItsDiagnosticAfterTheNextSongLoads() {
        music.addTracks(List.of(first, second));
        music.restorePlaylist(List.of(folder.resolve("missing.mp3"), second));
        assertTrue(music.next());
        assertEquals(second, music.currentTrack());
        assertFalse(music.error().isBlank());
        assertTrue(music.load(second));
        assertEquals("", music.error());
    }

    @Test void failureWhileLoadingSkipsToNextSongAndPausedFailureDoesNotAutoplay() {
        music.addTracks(List.of(first,second));music.play();
        players.getLast().emit(LOADING);players.getLast().error.accept("decode failed");
        assertEquals(second,music.currentTrack());assertEquals(PLAYING,music.status());
        assertEquals("decode failed", music.error(), "Recovery must keep the diagnostic available");
        music.pause();int before=players.size();players.getLast().error.accept("device lost");
        assertEquals(FAILED,music.status());assertEquals(before,players.size());
        assertFalse(music.isPlaybackRequested());
    }

    @Test void everyAsynchronousFailureIsTriedOnlyOnceUntilAnExplicitRetry() {
        music.addTracks(List.of(first, second, third));
        music.play();
        for (int i=0; i<3; i++) players.getLast().error.accept("bad codec");
        assertEquals(3, players.size());
        assertEquals(FAILED, music.status());
        assertFalse(music.isPlaybackRequested());
        players.getFirst().error.accept("stale");
        assertEquals(3,players.size());
        assertTrue(music.play());
        assertEquals(4,players.size());
    }

    @Test void synchronousFirstTrackFailureStillReportsSuccessfulFallbackPlayback() {
        var fallback = new MusicService(path -> new Player(path) {
            @Override public void play() {
                if(path.equals(first)) throw new IllegalStateException("bad first file");
                super.play();
            }
        }, () -> {});
        fallback.addTracks(List.of(first,second));assertTrue(fallback.play());
        assertEquals(second,fallback.currentTrack());assertEquals(PLAYING,fallback.status());
    }

    @Test void synchronousPlaybackFailuresDoNotRecurseOrRetryForever() {
        var broken = new MusicService(path -> new Player(path) {
            @Override public void play() { error.accept("failed while starting"); }
        }, () -> {});
        broken.addTracks(List.of(first,second,third));
        assertFalse(broken.play());
        assertEquals(FAILED,broken.status());
        assertFalse(broken.isPlaybackRequested());
    }

    @Test void removingPlayingTrackContinuesAndRemovingLastTrackDisposesAudio() {
        music.addTracks(List.of(first,second,third));music.play();
        assertTrue(music.removeTrack(first));
        assertEquals(second,music.currentTrack());assertEquals(PLAYING,music.status());
        assertEquals(1,players.getFirst().disposals);
        assertTrue(music.removeTrack(third)); assertEquals(second,music.currentTrack());
        assertTrue(music.removeTrack(second));assertEquals(EMPTY,music.status());
        assertTrue(music.tracks().isEmpty());assertNull(music.currentTrack());
        assertFalse(music.isPlaybackRequested());assertFalse(music.removeTrack(first));
    }

    @Test void removingAnotherEntryPreservesPausedSelection() {
        music.addTracks(List.of(first,second)); music.play(); music.next(); music.pause();
        assertTrue(music.removeTrack(first));assertEquals(second,music.currentTrack());
        assertEquals(0,music.currentIndex());assertEquals(PAUSED,music.status());
        assertTrue(java.nio.file.Files.exists(first));
    }

    private static class Player implements MusicService.Playback {
        final Path file;
        Consumer<MusicService.Status> status = ignored -> { };
        Consumer<String> error = ignored -> { };
        MusicService.Status current = READY;
        double volume;
        int plays, disposals;
        Player(Path file) { this.file = file; }
        void emit(MusicService.Status value) { current = value; status.accept(value); }
        public void play() { plays++; emit(PLAYING); }
        public void pause() { emit(PAUSED); }
        public void setVolume(double value) { volume = value; }
        public void dispose() { disposals++; }
        public MusicService.Status status() { return current; }
        public String error() { return null; }
        public void onStatus(Consumer<MusicService.Status> listener) { status = listener; }
        public void onError(Consumer<String> listener) { error = listener; }
    }
}

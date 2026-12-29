package Model.music;

import Model.game.Game;
import Model.game.GameBuilder;
import Model.player.Player;
import Model.player.PlayerColor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** Pure file tests; all writes stay in JUnit's temporary directory, never the user's library. */
class MusicSettingsFileTest {
    @TempDir Path folder;

    private Path file() { return folder.resolve("music/settings.properties"); }
    private MusicSettingsFile store() { return new MusicSettingsFile(file()); }
    private MusicSettingsFile.Settings settings(String name, double volume) {
        return new MusicSettingsFile.Settings(List.of(folder.resolve(name)), volume);
    }

    @Test void missingFileReturnsDefaultsWithoutCreatingAnyFiles() {
        var result = store().load();
        assertTrue(result.succeeded());
        assertEquals("", result.error());
        assertEquals(MusicSettingsFile.DEFAULTS, result.settings());
        assertEquals(List.of(), result.settings().tracks());
        assertEquals(0.5, result.settings().volume());
        assertFalse(Files.exists(file().getParent()));
    }

    @Test void savingOverDamagedMetadataKeepsAnExactBackup() throws Exception {
        Files.createDirectories(file().getParent());
        byte[] damaged={0,1,2,3,100,50};Files.write(file(),damaged);
        assertTrue(store().save(settings("new.mp3",0.4)).saved());
        try(var files=Files.list(file().getParent())) {
            var backups=files.filter(p->p.getFileName().toString().startsWith("settings-corrupt-")).toList();
            assertEquals(1,backups.size());assertArrayEquals(damaged,Files.readAllBytes(backups.getFirst()));
        }
    }

    @Test void defaultPathIsInsideTheApplicationsMusicDirectory() {
        assertEquals(Path.of(System.getProperty("user.home"), "Ludo Sloth", "music", "settings.properties"),
                Controller.music.MusicPaths.settingsFile());
    }

    @Test void roundTripPreservesOrderUnicodeSpacesAndPropertiesPunctuation() throws Exception {
        var original = new MusicSettingsFile.Settings(List.of(
                folder.resolve("سبع أرواح.mp3"), folder.resolve("שיר שני # = !.MP3"),
                folder.resolve("third song.mp3")), 0.37);
        var saved = store().save(original);
        assertTrue(saved.saved(), saved.error());
        assertEquals("", saved.error());
        // A new instance simulates a later application launch, with no shared in-memory data.
        var loaded = new MusicSettingsFile(file()).load();
        assertTrue(loaded.succeeded(), loaded.error());
        assertEquals(original, loaded.settings());
        assertTrue(Files.readString(file(), StandardCharsets.UTF_8).contains("سبع أرواح"));
        assertNoTemporaryFiles();
    }

    @Test void emptyPlaylistAndBothVolumeBoundsCanBeSaved() {
        for (double volume : new double[]{0, 1}) {
            var expected = new MusicSettingsFile.Settings(List.of(), volume);
            assertTrue(store().save(expected).saved());
            assertEquals(expected, store().load().settings());
        }
    }

    @Test void settingsAreAnImmutableSnapshotWithNormalizedPaths() {
        var input = new ArrayList<>(List.of(folder.resolve("sub/../song.mp3")));
        var snapshot = new MusicSettingsFile.Settings(input, 0.45);
        input.clear();
        assertEquals(List.of(folder.resolve("song.mp3")), snapshot.tracks());
        assertThrows(UnsupportedOperationException.class, () -> snapshot.tracks().clear());
    }

    @Test void invalidVolumesAndNonMp3PathsCannotBecomeSettings() {
        for (double invalid : new double[]{-0.01, 1.01, Double.NaN,
                Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class,
                    () -> new MusicSettingsFile.Settings(List.of(), invalid));
        }
        assertThrows(IllegalArgumentException.class,
                () -> new MusicSettingsFile.Settings(List.of(folder.resolve("wrong.wav")), 0.5));
        assertThrows(NullPointerException.class, () -> new MusicSettingsFile.Settings(null, 0.5));
        var withNull = new ArrayList<Path>();
        withNull.add(null);
        assertThrows(NullPointerException.class, () -> new MusicSettingsFile.Settings(withNull, 0.5));
    }

    @Test void replacementRemovesOldEntriesAndPersistsOnlyTheNewSnapshot() throws Exception {
        assertTrue(store().save(new MusicSettingsFile.Settings(List.of(folder.resolve("old-one.mp3"),
                folder.resolve("old-two.mp3")), 0.1)).saved());
        var next = settings("new.mp3", 0.8);
        assertTrue(store().save(next).saved());
        assertEquals(next, store().load().settings());
        String stored = Files.readString(file());
        assertFalse(stored.contains("old-one.mp3"));
        assertFalse(stored.contains("track.1="));
        assertNoTemporaryFiles();
    }

    @Test void hundredsOfEntriesUsePlaylistOrderNotLexicographicKeyOrder() {
        var tracks = IntStream.range(0, 250).mapToObj(i -> folder.resolve("song " + i + ".mp3")).toList();
        var expected = new MusicSettingsFile.Settings(tracks, 0.8123456789);
        assertTrue(store().save(expected).saved());
        assertEquals(expected, store().load().settings());
    }

    @Test void missingAudioFilesAreMetadataAndAreNeverOpenedOrRewritten() {
        var expected = settings("not-downloaded.mp3", 0.2);
        assertFalse(Files.exists(expected.tracks().getFirst()));
        assertTrue(store().save(expected).saved());
        assertEquals(expected, store().load().settings());
        assertFalse(Files.exists(expected.tracks().getFirst()));
    }

    static Stream<String> invalidDocuments() {
        return Stream.of(
                "", "not a settings document",
                "format.version=2\nvolume=0.5\ntrack.count=0\n",
                "format.version=1\ntrack.count=0\n",
                "format.version=1\nvolume=0.5\n",
                "format.version=1\nvolume=NaN\ntrack.count=0\n",
                "format.version=1\nvolume=Infinity\ntrack.count=0\n",
                "format.version=1\nvolume=1.5\ntrack.count=0\n",
                "format.version=1\nvolume=-0.1\ntrack.count=0\n",
                "format.version=1\nvolume=not-a-number\ntrack.count=0\n",
                "format.version=1\nvolume=0.5\ntrack.count=-1\n",
                "format.version=1\nvolume=0.5\ntrack.count=bad\n",
                "format.version=1\nvolume=0.5\ntrack.count=2\ntrack.0=relative.mp3\n",
                "format.version=1\nvolume=0.5\ntrack.count=1\n",
                "format.version=1\nvolume=0.5\ntrack.count=1\ntrack.0=relative.mp3\n",
                "format.version=1\nvolume=0.5\ntrack.count=0\ninvalid=\\uZZZZ\n");
    }

    @ParameterizedTest
    @MethodSource("invalidDocuments")
    void malformedDataReturnsDefaultsWithAnErrorAndLeavesTheFileUntouched(String contents) throws Exception {
        Files.createDirectories(file().getParent());
        Files.writeString(file(), contents);
        var result = assertDoesNotThrow(() -> store().load());
        assertFalse(result.succeeded());
        assertFalse(result.error().isBlank());
        assertEquals(MusicSettingsFile.DEFAULTS, result.settings());
        assertEquals(contents, Files.readString(file()));
    }

    @Test void impossibleEntryCountIsRejectedBeforeAllocatingOrLooping() throws Exception {
        Files.createDirectories(file().getParent());
        Files.writeString(file(), "format.version=1\nvolume=0.5\ntrack.count=2147483647\n");
        var result = assertTimeoutPreemptively(Duration.ofSeconds(2), () -> store().load());
        assertFalse(result.succeeded());
        assertEquals(MusicSettingsFile.DEFAULTS, result.settings());
    }

    @Test void malformedUtf8AndDirectoriesAreReportedWithoutThrowing() throws Exception {
        Files.createDirectories(file().getParent());
        byte[] invalid = {(byte) 0xc3, (byte) 0x28};
        Files.write(file(), invalid);
        assertFalse(assertDoesNotThrow(() -> store().load()).succeeded());
        assertArrayEquals(invalid, Files.readAllBytes(file()));
        Files.delete(file());
        Files.createDirectory(file());
        assertFalse(assertDoesNotThrow(() -> store().load()).succeeded());
        assertTrue(Files.isDirectory(file()));
    }

    @Test void failedAtomicReplacementPreservesEarlierSettingsAndCleansTemporaryFiles() throws Exception {
        var earlier = settings("earlier.mp3", 0.25);
        assertTrue(store().save(earlier).saved());
        byte[] original = Files.readAllBytes(file());
        var failing = new MusicSettingsFile(file(), (temporary, target) -> {
            assertTrue(Files.size(temporary) > 0, "The new file is complete before replacement");
            assertArrayEquals(original, Files.readAllBytes(target));
            throw new IOException("Simulated full disk or failed replacement");
        });
        var result = assertDoesNotThrow(() -> failing.save(settings("new.mp3", 0.9)));
        assertFalse(result.saved());
        assertTrue(result.error().contains("Simulated full disk"));
        assertArrayEquals(original, Files.readAllBytes(file()));
        assertEquals(earlier, store().load().settings());
        assertNoTemporaryFiles();
    }

    @Test void unsupportedAtomicMoveNeverFallsBackToAnUnsafeOverwrite() throws Exception {
        var earlier = settings("earlier.mp3", 0.3);
        assertTrue(store().save(earlier).saved());
        byte[] original = Files.readAllBytes(file());
        var failing = new MusicSettingsFile(file(), (temporary, target) -> {
            throw new AtomicMoveNotSupportedException(temporary.toString(), target.toString(), "Unsupported");
        });
        assertFalse(assertDoesNotThrow(() -> failing.save(settings("new.mp3", 0.9))).saved());
        assertArrayEquals(original, Files.readAllBytes(file()));
        assertNoTemporaryFiles();
    }

    @Test void accessRestrictionsReturnFailureAndPreserveTheOldFile() throws Exception {
        assertTrue(store().save(settings("earlier.mp3", 0.1)).saved());
        byte[] original = Files.readAllBytes(file());
        var denied = new MusicSettingsFile(file(), (temporary, target) -> { throw new SecurityException("Denied"); });
        var result = assertDoesNotThrow(() -> denied.save(settings("new.mp3", 0.9)));
        assertFalse(result.saved());
        assertTrue(result.error().contains("Denied"));
        assertArrayEquals(original, Files.readAllBytes(file()));
        assertNoTemporaryFiles();
    }

    @Test void firstSaveFailureLeavesNoPartialSettingsFile() throws Exception {
        var failing = new MusicSettingsFile(file(), (temporary, target) -> { throw new IOException("Cannot publish"); });
        assertFalse(failing.save(settings("first.mp3", 0.2)).saved());
        assertFalse(Files.exists(file()));
        assertTrue(store().load().succeeded());
        assertNoTemporaryFiles();
    }

    @Test void failedSaveCanBeRetriedAfterAFolderProblemIsFixed() throws Exception {
        Path blocked = folder.resolve("music");
        Files.writeString(blocked, "Existing data");
        var expected = settings("song.mp3", 0.6);
        assertFalse(assertDoesNotThrow(() -> store().save(expected)).saved());
        assertEquals("Existing data", Files.readString(blocked));
        Files.delete(blocked);
        assertTrue(store().save(expected).saved());
        assertEquals(expected, store().load().settings());
        assertNoTemporaryFiles();
    }

    @Test void aDirectoryAtTheDestinationIsNotDeletedOrOverwritten() throws Exception {
        Files.createDirectories(file());
        Path protectedFile = Files.writeString(file().resolve("keep.txt"), "Preserve me");
        assertFalse(assertDoesNotThrow(() -> store().save(settings("song.mp3", 0.4))).saved());
        assertEquals("Preserve me", Files.readString(protectedFile));
        assertNoTemporaryFiles();
    }

    @Test void nullSnapshotIsReportedWithoutOverwritingPreviouslySavedData() throws Exception {
        assertTrue(store().save(settings("earlier.mp3", 0.2)).saved());
        byte[] original = Files.readAllBytes(file());
        assertFalse(assertDoesNotThrow(() -> store().save(null)).saved());
        assertArrayEquals(original, Files.readAllBytes(file()));
        assertNoTemporaryFiles();
    }

    @Test void failedMusicSaveDoesNotChangeTheGameAndDoesNotPreventRollingAndMoving() throws Exception {
        AtomicInteger rolls = new AtomicInteger();
        Game game = new GameBuilder(List.of(new Player("Green", PlayerColor.GREEN),
                new Player("Blue", PlayerColor.BLUE)))
                .standardDie(() -> { rolls.incrementAndGet(); return 6; }).firstPlayerStarts().build();
        var beforeOccupancy = new HashMap<Model.board.Position, List<Model.player.Piece>>();
        game.board().occupancy().forEach((position, pieces) -> beforeOccupancy.put(position, List.copyOf(pieces)));
        var phase = game.turnManager().phase();
        var player = game.turnManager().currentPlayer();
        Files.writeString(folder.resolve("music"), "Not a directory");
        var result = assertDoesNotThrow(() -> store().save(settings("song.mp3", 0.5)));
        assertFalse(result.saved());
        assertEquals(beforeOccupancy, game.board().occupancy());
        assertEquals(phase, game.turnManager().phase());
        assertEquals(player, game.turnManager().currentPlayer());
        assertEquals(0, rolls.get());
        game.roll();
        assertEquals(1, rolls.get());
        assertFalse(game.legalMoves().isEmpty());
        var move = game.legalMoves().getFirst();
        game.play(move.piece());
        assertTrue(game.board().occupancy().get(move.destination()).contains(move.piece()));
    }

    private void assertNoTemporaryFiles() throws IOException {
        try (var files = Files.list(file().getParent())) {
            assertFalse(files.anyMatch(path -> path.getFileName().toString().startsWith("music-settings-")
                    && path.getFileName().toString().endsWith(".tmp")));
        }
    }
}

package Controller.music;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class MusicLibraryTest {
    @TempDir Path folder;
    private Path root() { return folder.resolve("app/tracks"); }
    private MusicLibrary library() { return new MusicLibrary(root()); }
    private Path source(String relative, String bytes) throws IOException {
        Path file = folder.resolve(relative);
        Files.createDirectories(file.getParent());
        return Files.writeString(file, bytes);
    }
    private Path stored(MusicLibrary.ImportResult result) {
        assertEquals("", result.error());
        assertEquals(1, result.storedTracks().size());
        return result.storedTracks().getFirst();
    }

    @Test void copiesBytesIntoTheLibraryPreservingUnicodeFilenameAndOriginal() throws Exception {
        Path original = source("downloads/سبع أرواح.mp3", "first audio bytes");
        Path copy = stored(library().importTracks(List.of(original)));
        assertNotEquals(original, copy);
        assertTrue(copy.startsWith(root().toRealPath()));
        assertEquals(original.getFileName(), copy.getFileName());
        assertEquals("first audio bytes", Files.readString(copy));
        assertEquals("first audio bytes", Files.readString(original));
        assertNoTemporaryFiles();
    }

    @Test void deletingTheOriginalDoesNotDeleteTheImportedSong() throws Exception {
        Path original = source("downloads/song.mp3", "audio");
        Path copy = stored(library().importTracks(List.of(original)));
        Files.delete(original);
        assertEquals("audio", Files.readString(copy));
        assertTrue(Files.isRegularFile(copy));
    }

    @Test void movingTheOriginalDoesNotChangeTheImportedSong() throws Exception {
        Path original = source("downloads/song.mp3", "audio");
        Path copy = stored(library().importTracks(List.of(original)));
        Files.move(original, folder.resolve("moved.mp3"));
        assertEquals("audio", Files.readString(copy));
        assertEquals("audio", Files.readString(folder.resolve("moved.mp3")));
    }

    @Test void differentSongsWithTheSameFilenameNeverOverwriteEachOther() throws Exception {
        Path a = source("one/song.mp3", "first");
        Path b = source("two/song.mp3", "second");
        var result = library().importTracks(List.of(a, b));
        assertEquals("", result.error());
        assertEquals(2, result.storedTracks().size());
        assertEquals("first", Files.readString(result.storedTracks().get(0)));
        assertEquals("second", Files.readString(result.storedTracks().get(1)));
        assertEquals(a.getFileName(), result.storedTracks().get(0).getFileName());
        assertEquals(b.getFileName(), result.storedTracks().get(1).getFileName());
    }

    @Test void identicalContentIsReusedAcrossRepeatedImportsAndRenamedSources() throws Exception {
        Path a = source("one/a.mp3", "same audio");
        Path b = source("two/another name.MP3", "same audio");
        Path first = stored(library().importTracks(List.of(a)));
        var result = library().importTracks(List.of(a, b, a));
        assertEquals(List.of(first), result.storedTracks());
        assertEquals(1, audioFiles());
        assertNoTemporaryFiles();
    }

    @Test void alreadyOwnedFilesAreReturnedWithoutCopyingOrHashingThemAgain() throws Exception {
        Path original = source("downloads/song.mp3", "audio");
        AtomicInteger copies = new AtomicInteger();
        var library = new MusicLibrary(root(), (from, to) -> {
            copies.incrementAndGet();
            Files.copy(from, to, StandardCopyOption.REPLACE_EXISTING);
        }, (from, to) -> Files.move(from, to, StandardCopyOption.ATOMIC_MOVE));
        Path owned = stored(library.importTracks(List.of(original)));
        assertEquals(owned, stored(library.importTracks(List.of(owned))));
        assertEquals(1, copies.get());
    }

    @Test void partialBatchFailureKeepsSuccessfulFilesAndReportsMissingAndNonMp3Sources() throws Exception {
        Path a = source("downloads/a.mp3", "first");
        Path b = source("downloads/b.mp3", "second");
        Path wrong = source("downloads/wrong.wav", "wrong");
        Path missing = folder.resolve("missing.mp3");
        var result = library().importTracks(List.of(a, missing, wrong, b));
        assertEquals(2, result.storedTracks().size());
        assertFalse(result.error().isBlank());
        assertTrue(result.error().contains("missing.mp3"));
        assertTrue(result.error().contains("wrong.wav"));
        assertEquals("first", Files.readString(result.storedTracks().get(0)));
        assertEquals("second", Files.readString(result.storedTracks().get(1)));
        assertTrue(result.restoredTracks().contains(missing), "Migration does not erase unavailable references");
    }

    @Test void failedCopyDoesNotPublishPartialAudioOrChangeExistingMusic() throws Exception {
        Path old = stored(library().importTracks(List.of(source("downloads/old.mp3", "old audio"))));
        Path original = source("downloads/new.mp3", "new audio");
        var failing = new MusicLibrary(root(), (from, to) -> {
            Files.writeString(to, "partial");
            throw new IOException("Simulated disk full");
        }, (from, to) -> fail("Partial bytes must never be published"));
        var result = failing.importTracks(List.of(original));
        assertTrue(result.storedTracks().isEmpty());
        assertTrue(result.error().contains("disk full"));
        assertEquals("old audio", Files.readString(old));
        assertEquals("new audio", Files.readString(original));
        assertEquals(1, audioFiles());
        assertNoTemporaryFiles();
    }

    @Test void failedAtomicPublishKeepsTheOriginalAndRemovesTheTemporaryCopy() throws Exception {
        Path original = source("downloads/song.mp3", "audio");
        var failing = new MusicLibrary(root(), (from, to) -> Files.copy(from, to, StandardCopyOption.REPLACE_EXISTING),
                (from, to) -> { throw new AtomicMoveNotSupportedException(from.toString(), to.toString(), "Unsupported"); });
        assertTrue(failing.importTracks(List.of(original)).storedTracks().isEmpty());
        assertEquals("audio", Files.readString(original));
        assertEquals(0, audioFiles());
        assertNoTemporaryFiles();
    }

    @Test void cancellationRemovesPartiallyCopiedBytes() throws Exception {
        Path original = source("downloads/song.mp3", "audio");
        var cancelled = new MusicLibrary(root(), (from, to) -> {
            Files.writeString(to, "partial");
            throw new InterruptedIOException("Cancelled");
        }, (from, to) -> fail("Cancelled imports cannot be published"));
        assertTrue(cancelled.importTracks(List.of(original)).storedTracks().isEmpty());
        assertEquals("audio", Files.readString(original));
        assertNoTemporaryFiles();
    }

    @Test void blockedLibraryFolderIsANonFatalPerFileFailure() throws Exception {
        Path original = source("downloads/song.mp3", "audio");
        Files.createDirectories(root().getParent());
        Files.writeString(root(), "Keep this file");
        var result = library().importTracks(List.of(original));
        assertTrue(result.storedTracks().isEmpty());
        assertFalse(result.error().isBlank());
        assertEquals("Keep this file", Files.readString(root()));
        assertEquals("audio", Files.readString(original));
    }

    @Test void aManuallyChangedLibraryFileIsNotOverwrittenOnReimport() throws Exception {
        Path original = source("downloads/song.mp3", "original audio");
        Path first = stored(library().importTracks(List.of(original)));
        Files.writeString(first, "Changed by someone");
        Path recovered = stored(library().importTracks(List.of(original)));
        assertNotEquals(first, recovered);
        assertEquals("Changed by someone", Files.readString(first));
        assertEquals("original audio", Files.readString(recovered));
        assertEquals(recovered, stored(library().importTracks(List.of(original))));
        assertEquals(2, audioFiles());
    }

    @Test void anExternalSymlinkInsideTheLibraryIsCopiedInsteadOfMistakenForAnOwnedFile() throws Exception {
        Path original = source("downloads/song.mp3", "audio");
        Files.createDirectories(root());
        Path alias = root().resolve("alias.mp3");
        try { Files.createSymbolicLink(alias, original); }
        catch (IOException | UnsupportedOperationException unsupported) { assumeTrue(false, "Symlinks unavailable"); }
        Path copy = stored(library().importTracks(List.of(alias)));
        assertFalse(Files.isSymbolicLink(copy));
        assertNotEquals(alias, copy);
        Files.delete(original);
        assertEquals("audio", Files.readString(copy));
    }

    @Test void emptyImportDoesNotCreateLibraryFolders() {
        var result = library().importTracks(List.of());
        assertTrue(result.results().isEmpty());
        assertEquals("", result.error());
        assertFalse(Files.exists(root()));
    }

    private long audioFiles() throws IOException {
        try (var paths = Files.walk(root())) {
            return paths.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".mp3")).count();
        }
    }
    private void assertNoTemporaryFiles() throws IOException {
        try (var paths = Files.walk(root())) {
            assertFalse(paths.anyMatch(path -> path.getFileName().toString().startsWith("import-")
                    && path.getFileName().toString().endsWith(".tmp")));
        }
    }
}

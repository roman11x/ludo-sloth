package Model.music;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Collectors;

/** Owns complete copies of imported audio. Source files are only ever read, never changed. */
public final class MusicLibrary {
    /** One attempted import: original path, owned path if successful, and failure details. */
    public record TrackResult(Path source, Path stored, String error) { }
    /** Immutable ordered results, including failures retained during migration. */
    public record ImportResult(List<TrackResult> results) {
        /** Takes an immutable snapshot of all per-file outcomes. */
        public ImportResult { results = List.copyOf(results); }
        /** Returns distinct completed copies in the original selection order. */
        public List<Path> storedTracks() {
            return results.stream().map(TrackResult::stored).filter(Objects::nonNull).distinct().toList();
        }
        /** Migration keeps unavailable references so temporary source failures do not erase a list. */
        public List<Path> restoredTracks() {
            return results.stream().map(result -> result.stored() != null ? result.stored() : result.source())
                    .filter(Objects::nonNull).distinct().toList();
        }
        /** Returns full per-file diagnostics for a tooltip or log. */
        public String error() {
            return results.stream().map(TrackResult::error).filter(message -> !message.isEmpty())
                    .collect(Collectors.joining("\n"));
        }
    }

    @FunctionalInterface interface Copy { void copy(Path source, Path temporary) throws IOException; }
    @FunctionalInterface interface Publish { void move(Path temporary, Path target) throws IOException; }
    private final Path directory;
    private final Copy copy;
    private final Publish publish;

    /** Creates an owned MP3 library at the supplied directory. */
    public MusicLibrary(Path directory) {
        this(directory, MusicLibrary::copyInterruptibly,
                (temporary, target) -> Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE));
    }

    MusicLibrary(Path directory, Copy copy, Publish publish) {
        this.directory = Objects.requireNonNull(directory).toAbsolutePath().normalize();
        this.copy = Objects.requireNonNull(copy);
        this.publish = Objects.requireNonNull(publish);
    }

    /** Blocking I/O: call on the music storage worker, never on JavaFX. Failures are per-file data. */
    public ImportResult importTracks(List<Path> sources) {
        return importTracks(sources, ignored -> { });
    }

    /** Reports each completed file immediately, including when a later file is cancelled. */
    public ImportResult importTracks(List<Path> sources, java.util.function.Consumer<TrackResult> completed) {
        var results = new ArrayList<TrackResult>();
        for (Path source : List.copyOf(sources)) {
            TrackResult result = importOne(source);
            results.add(result);
            completed.accept(result);
        }
        return new ImportResult(results);
    }

    private TrackResult importOne(Path input) {
        Path source = input.toAbsolutePath().normalize();
        Path temporary = null;
        try {
            checkInterrupted();
            if (source.getFileName() == null
                    || !source.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".mp3")
                    || !Files.isRegularFile(source) || !Files.isReadable(source)) {
                throw new IOException("Please choose a readable MP3 file");
            }
            Path realSource = source.toRealPath();
            Files.createDirectories(directory);
            Path root = directory.toRealPath();
            if (realSource.startsWith(root)
                    && realSource.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".mp3")) {
                return new TrackResult(source, realSource, "");
            }

            temporary = Files.createTempFile(root, "import-", ".tmp");
            copy.copy(realSource, temporary);
            checkInterrupted();
            Path contentDirectory = root.resolve(hash(temporary));
            Files.createDirectories(contentDirectory);
            // Repeated imports reuse identical bytes, even when selected under another filename.
            try (var files = Files.walk(contentDirectory, 2)) {
                for (Path existing : files.toList()) {
                    if (Files.isRegularFile(existing, LinkOption.NOFOLLOW_LINKS)
                            && existing.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".mp3")
                            && Files.mismatch(existing, temporary) == -1) {
                        return new TrackResult(source, existing, "");
                    }
                }
            }
            Path target = contentDirectory.resolve(source.getFileName());
            if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
                // Never overwrite a referenced file, even if someone altered it inside the library.
                target = Files.createTempDirectory(contentDirectory, "copy-").resolve(source.getFileName());
            }
            publish.move(temporary, target);
            temporary = null;
            return new TrackResult(source, target, "");
        } catch (IOException | RuntimeException failure) {
            return new TrackResult(source, null, "Could not import " + source.getFileName() + ": "
                    + (failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage()));
        } finally {
            if (temporary != null) {
                try { Files.deleteIfExists(temporary); }
                catch (IOException | RuntimeException ignored) { /* Cleanup cannot interrupt a game. */ }
            }
        }
    }

    private static void copyInterruptibly(Path source, Path target) throws IOException {
        try (var input = Files.newInputStream(source); var output = Files.newOutputStream(target)) {
            byte[] bytes = new byte[64 * 1024];
            int count;
            while ((count = input.read(bytes)) != -1) {
                checkInterrupted();
                output.write(bytes, 0, count);
            }
        }
    }

    private static String hash(Path file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (var input = Files.newInputStream(file)) {
                byte[] bytes = new byte[64 * 1024];
                int count;
                while ((count = input.read(bytes)) != -1) {
                    checkInterrupted();
                    digest.update(bytes, 0, count);
                }
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IOException("File fingerprint unavailable", unavailable);
        }
    }

    private static void checkInterrupted() throws InterruptedIOException {
        if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Music import cancelled");
    }
}

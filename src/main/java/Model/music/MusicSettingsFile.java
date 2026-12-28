package Model.music;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Properties;

/**
 * Persists playlist paths and volume only, with no JavaFX, player or Game dependency. Loading never
 * modifies a file; a failed save is returned as data. Integration should perform this I/O off the UI
 * thread using an immutable Settings snapshot. Copying audio into the library is a separate step.
 */
public final class MusicSettingsFile {
    /** A snapshot, not a live reference to a service's mutable playlist. Paths need not exist yet. */
    public record Settings(List<Path> tracks, double volume) {
        /** Validates and snapshots normalized MP3 paths and volume without accessing files. */
        public Settings {
            Objects.requireNonNull(tracks, "tracks");
            if (!Double.isFinite(volume) || volume < 0 || volume > 1) {
                throw new IllegalArgumentException("Volume must be a finite number between 0 and 1");
            }
            tracks = tracks.stream().map(track -> {
                Path normalized = Objects.requireNonNull(track, "track").toAbsolutePath().normalize();
                if (normalized.getFileName() == null
                        || !normalized.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".mp3")) {
                    throw new IllegalArgumentException("Playlist entries must be MP3 file paths");
                }
                return normalized;
            }).toList();
        }
    }

    /** Metadata or safe defaults, together with a nonfatal storage error if present. */
    public record LoadResult(Settings settings, String error) {
        /** Returns whether settings were loaded without a format or storage error. */
        public boolean succeeded() { return error.isEmpty(); }
    }

    /** Whether metadata was published successfully and any nonfatal failure details. */
    public record SaveResult(boolean saved, String error) { }

    /** Silent first-launch preferences; an empty playlist never starts playback. */
    public static final Settings DEFAULTS = new Settings(List.of(), 0.5);
    private static final String VERSION = "1";
    private final Path file;
    private final AtomicReplace replace;

    @FunctionalInterface
    interface AtomicReplace {
        void move(Path temporary, Path target) throws IOException;
    }

    /** Creates a metadata store at an explicit path without reading or writing until requested. */
    public MusicSettingsFile(Path file) {
        this(file, (temporary, target) -> Files.move(temporary, target,
                StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING));
    }

    // Deterministic write-failure tests do not depend on the machine's permissions or free space.
    MusicSettingsFile(Path file, AtomicReplace replace) {
        this.file = Objects.requireNonNull(file, "file").toAbsolutePath().normalize();
        this.replace = Objects.requireNonNull(replace, "replace");
    }

    /**
     * A missing file is a normal first launch. Invalid/unreadable data returns defaults and an error,
     * leaving the original file untouched. Missing audio files are retained as metadata: playback or
     * library integration decides how to report/skip them, without this component opening any audio.
     */
    public LoadResult load() {
        try {
            Properties values = new Properties();
            try (var reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                values.load(reader);
            }
            if (!VERSION.equals(required(values, "format.version"))) {
                throw new IllegalArgumentException("Unsupported music settings version");
            }
            double volume = Double.parseDouble(required(values, "volume"));
            int count = Integer.parseInt(required(values, "track.count"));
            // Reject corrupt counts before allocating or looping through entries that do not exist.
            if (count < 0 || count > values.size()) {
                throw new IllegalArgumentException("Invalid playlist length");
            }
            List<Path> tracks = new ArrayList<>(count);
            for (int index = 0; index < count; index++) {
                Path track = Path.of(required(values, "track." + index));
                if (!track.isAbsolute()) {
                    throw new IllegalArgumentException("Stored music paths must be absolute");
                }
                tracks.add(track);
            }
            return new LoadResult(new Settings(tracks, volume), "");
        } catch (NoSuchFileException missing) {
            return new LoadResult(DEFAULTS, "");
        } catch (IOException | RuntimeException failure) {
            return new LoadResult(DEFAULTS, message("Could not load music settings", failure));
        }
    }

    /**
     * Writes in the target directory, then publishes the complete file in one atomic replacement.
     * No non-atomic overwrite fallback: a filesystem that cannot replace safely reports failure.
     * The caller may retain the in-memory settings and offer a retry without interrupting a game.
     */
    public SaveResult save(Settings settings) {
        Path temporary = null;
        try {
            Objects.requireNonNull(settings, "settings");
            Properties values = new Properties();
            values.setProperty("format.version", VERSION);
            values.setProperty("volume", Double.toString(settings.volume()));
            values.setProperty("track.count", Integer.toString(settings.tracks().size()));
            for (int index = 0; index < settings.tracks().size(); index++) {
                values.setProperty("track." + index, settings.tracks().get(index).toString());
            }
            // Preserve a damaged file byte-for-byte before replacing it with new preferences.
            // If backup creation fails, fail the save and leave the original untouched.
            if (Files.isRegularFile(file) && !load().succeeded()) {
                Path backup = Files.createTempFile(file.getParent(), "settings-corrupt-", ".properties");
                Files.copy(file, backup, StandardCopyOption.REPLACE_EXISTING);
            }
            Path parent = file.getParent();
            if (parent == null) throw new IOException("Music settings path must name a file");
            Files.createDirectories(parent);
            temporary = Files.createTempFile(parent, "music-settings-", ".tmp");
            try (var writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
                values.store(writer, "Ludo background music settings");
            }
            replace.move(temporary, file);
            temporary = null;
            return new SaveResult(true, "");
        } catch (IOException | RuntimeException failure) {
            return new SaveResult(false, message("Could not save music settings", failure));
        } finally {
            if (temporary != null) {
                try { Files.deleteIfExists(temporary); }
                catch (IOException | RuntimeException ignored) {
                    // Best effort only: cleanup must not turn a reported save failure into a crash.
                }
            }
        }
    }

    private static String required(Properties values, String key) {
        String value = values.getProperty(key);
        if (value == null) throw new IllegalArgumentException("Missing music setting: " + key);
        return value;
    }

    private static String message(String action, Exception failure) {
        String detail = failure.getMessage();
        return action + ": " + (detail == null || detail.isBlank() ? failure.getClass().getSimpleName() : detail);
    }
}

package Controller.music;

import javafx.application.Platform;
import javafx.beans.property.ReadOnlyDoubleProperty;
import javafx.beans.property.ReadOnlyDoubleWrapper;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Application-owned background audio, independent of games and screens. Construction is silent
 * and does not open the media backend. Call mutating methods on the JavaFX application thread.
 * Loading never starts playback automatically. Audio failures are exposed as data, not dialogs
 * or exceptions that could interrupt a game. The application closes this service in its stop hook.
 */
public final class MusicService implements AutoCloseable {
    /** Observable audio lifecycle states; failures never signal a game failure. */
    public enum Status { EMPTY, LOADING, READY, PLAYING, PAUSED, ENDED, FAILED, CLOSED }

    // The small backend boundary lets lifecycle/error tests run without an audio device or toolkit.
    interface Playback {
        void play();
        void pause();
        void setVolume(double volume);
        void dispose();
        Status status();
        String error();
        void onStatus(Consumer<Status> listener);
        void onError(Consumer<String> listener);
        default void onTime(java.util.function.BiConsumer<Double, Double> listener) { }
        default void seek(double seconds) { }

    }

    private final Function<Path, Playback> factory;
    private final Runnable checkThread;
    private final ReadOnlyObjectWrapper<Status> status = new ReadOnlyObjectWrapper<>(Status.EMPTY);
    private final ReadOnlyDoubleWrapper position = new ReadOnlyDoubleWrapper(0);
    private final ReadOnlyDoubleWrapper duration = new ReadOnlyDoubleWrapper(0);
    private final ReadOnlyDoubleWrapper volume = new ReadOnlyDoubleWrapper(0.5);
    private final ReadOnlyStringWrapper error = new ReadOnlyStringWrapper("");
    private final ObservableList<Path> tracks = FXCollections.observableArrayList();
    private final ObservableList<Path> publicTracks = FXCollections.unmodifiableObservableList(tracks);
    private final ReadOnlyIntegerWrapper currentIndex = new ReadOnlyIntegerWrapper(-1);
    private final java.util.Set<Path> failedTracks = new java.util.HashSet<>();
    private boolean advancing;
    private Playback player;
    private Path currentTrack;
    private final ReadOnlyBooleanWrapper playbackRequested = new ReadOnlyBooleanWrapper(false);

    /** Creates a silent application-owned player without opening an audio device. */
    public MusicService() {
        this(JavaFxMusicPlayer::new, () -> {
            if (!Platform.isFxApplicationThread()) {
                throw new IllegalStateException("Music controls must run on the JavaFX application thread");
            }
        });
    }

    MusicService(Function<Path, Playback> factory, Runnable checkThread) {
        this.factory = Objects.requireNonNull(factory);
        this.checkThread = Objects.requireNonNull(checkThread);
    }

    /**
     * Selects a readable local MP3, retaining the previous track if validation/construction fails.
     * True means the player was created; asynchronous decoding can still fail later (see error).
     */
    public boolean load(Path file) {
        checkOpen();
        if (!advancing) failedTracks.clear();
        Path normalized = readableMp3(file);
        if (normalized == null) return false;
        Playback next = null;
        try {
            next = Objects.requireNonNull(factory.apply(normalized));
            next.setVolume(volume.get());
        } catch (RuntimeException | LinkageError failure) {
            dispose(next);
            error.set(message(failure));
            return false;
        }

        Playback previous = player;
        Playback selected = next;
        player = selected; // Stale callbacks from the old player must not affect the new one.
        playbackRequested.set(false);
        currentTrack = normalized;
        currentIndex.set(tracks.indexOf(normalized));
        // Keep the diagnostic when an automatic recovery skips a failed track.
        // Selecting a track explicitly starts a fresh attempt and clears the old warning.
        if (!advancing) error.set("");
        position.set(0);
        duration.set(0);
        status.set(Status.LOADING);
        dispose(previous);
        try {
            selected.onTime((elapsed, total) -> {
                if (player != selected) return;
                double length = finiteSeconds(total);
                duration.set(length);
                position.set(Math.min(finiteSeconds(elapsed), length));
            });
            selected.onStatus(value -> {
                if (player == selected) {
                    if (value == Status.FAILED) fail(selected, selected.error());
                    else {
                        status.set(value);
                        if (value == Status.ENDED && player == selected && playbackRequested.get()) {
                            playbackRequested.set(false);
                            failedTracks.clear();
                            if (!tracks.isEmpty()) advance(1, true);
                        }
                    }
                }
            });
            selected.onError(message -> fail(selected, message));
            // Catch errors/readiness that happened before the callbacks were registered.
            if (player == selected) {
                if (selected.error() != null) fail(selected, selected.error());
                else if (selected.status() == Status.FAILED) fail(selected, null);
                else status.set(selected.status());
            }
        } catch (RuntimeException | LinkageError failure) {
            fail(selected, message(failure));
        }
        return player == selected;
    }

    /** Requests playback (also valid while loading); resumes a pause without resetting position. */
    public boolean play() {
        checkOpen();
        failedTracks.clear();
        if (player == null && !tracks.isEmpty()) {
            if (!advance(1, false)) return false;
        }
        return control(true);
    }

    /** Pauses current audio and cancels any outstanding request to play when ready. */
    public boolean pause() {
        checkOpen();
        return control(false);
    }

    private boolean control(boolean play) {
        Playback selected = player;
        if (selected == null) return false;
        playbackRequested.set(play);
        try {
            if (play) selected.play();
            else selected.pause();
            return player == selected || (play && player != null && playbackRequested.get());
        } catch (RuntimeException | LinkageError failure) {
            fail(selected, message(failure));
            return play && player != null && playbackRequested.get();
        }
    }

    /** Adds readable local files in order, ignoring duplicate normalized paths; does not autoplay. */
    public int addTracks(List<Path> files) {
        checkOpen();
        Objects.requireNonNull(files, "files");
        int added = 0;
        for (Path file : files) {
            Path normalized = readableMp3(file);
            if (normalized != null && !tracks.contains(normalized)) {
                tracks.add(normalized);
                if (normalized.equals(currentTrack)) currentIndex.set(tracks.indexOf(normalized));
                added++;
            }
        }
        return added;
    }

    /** Trusted persisted metadata: do no file probes on JavaFX and do not interrupt playback. */
    void restorePlaylist(List<Path> files) {
        checkOpen();
        var normalized = new LinkedHashSet<Path>();
        for (Path file : files) {
            Path path = Objects.requireNonNull(file).toAbsolutePath().normalize();
            if (path.getFileName() == null
                    || !path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".mp3")) {
                throw new IllegalArgumentException("Stored playlist entries must be MP3 paths");
            }
            normalized.add(path);
        }
        tracks.setAll(normalized);
        currentIndex.set(tracks.indexOf(currentTrack));
    }

    /** Wraps to the first track; continues playing only if playback was already requested. */
    public boolean next() {
        checkOpen();
        failedTracks.clear();
        return advance(1, playbackRequested.get());
    }

    /** Wraps to the last track. A paused playlist remains silent after either navigation action. */
    public boolean previous() {
        checkOpen();
        failedTracks.clear();
        return advance(-1, playbackRequested.get());
    }

    private boolean advance(int direction, boolean resume) {
        int count = tracks.size();
        int start = currentIndex.get();
        advancing = true;
        try {
            for (int step = 1; step <= count; step++) {
                int index = start < 0 ? (direction > 0 ? step - 1 : count - step)
                        : Math.floorMod(start + direction * step, count);
                Path path = tracks.get(index);
                if (failedTracks.contains(path)) continue;
                if (load(path) && (!resume || control(true))) return true;
                failedTracks.add(path);
            }
            playbackRequested.set(false);
            return false;
        } finally { advancing = false; }
    }

    /** Removes metadata only. Removing the playing entry continues at the next remaining song. */
    public boolean removeTrack(Path file) {
        checkOpen();
        Path path = Objects.requireNonNull(file).toAbsolutePath().normalize();
        int removed = tracks.indexOf(path);
        if (removed < 0) return false;
        boolean selected = path.equals(currentTrack);
        boolean resume = playbackRequested.get();
        tracks.remove(removed);
        failedTracks.remove(path);
        if (!selected) {
            currentIndex.set(tracks.indexOf(currentTrack));
            return true;
        }
        Playback old = player;
        player = null;
        position.set(0);
        duration.set(0);
        playbackRequested.set(false);
        currentTrack = null;
        currentIndex.set(-1);
        dispose(old);
        status.set(Status.EMPTY);
        if (!tracks.isEmpty()) {
            currentIndex.set(removed == 0 ? tracks.size() - 1 : removed - 1);
            advance(1, resume);
        }
        return true;
    }

    private Path readableMp3(Path file) {
        try {
            if (file != null && file.getFileName() != null
                    && file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".mp3")
                    && Files.isRegularFile(file) && Files.isReadable(file)) {
                return file.toAbsolutePath().normalize();
            }
            error.set("Please select a readable local MP3 file.");
        } catch (SecurityException failure) {
            error.set(message(failure));
        }
        return null;
    }

    /** An observable read-only playlist; library ownership and persistence are managed separately. */
    public ObservableList<Path> tracks() { return publicTracks; }
    /** -1 when no playlist entry is selected (standalone load is still supported). */
    public int currentIndex() { return currentIndex.get(); }
    /** Observes the selected playlist index, or minus one for no selected entry. */
    public ReadOnlyIntegerProperty currentIndexProperty() { return currentIndex.getReadOnlyProperty(); }
    /** Returns whether playback has been requested rather than paused. */
    public boolean isPlaybackRequested() { return playbackRequested.get(); }
    /** Observes whether playback should continue, including while the decoder is loading. */
    public ReadOnlyBooleanProperty playbackRequestedProperty() { return playbackRequested.getReadOnlyProperty(); }

    /** Per-player volume, from 0 (silent) to 1 (full); never changes the computer's volume. */
    public void setVolume(double value) {
        checkOpen();
        if (!Double.isFinite(value) || value < 0 || value > 1) {
            throw new IllegalArgumentException("Volume must be a finite number between 0 and 1");
        }
        volume.set(value);
        Playback selected = player;
        if (selected != null) {
            try {
                selected.setVolume(value);
            } catch (RuntimeException | LinkageError failure) {
                fail(selected, message(failure));
            }
        }
    }

    /** Moves within the current song without changing whether playback is paused or playing. */
    public boolean seek(double seconds) {
        checkOpen();
        if (player == null || duration.get() <= 0 || !Double.isFinite(seconds)
                || status.get() == Status.LOADING || status.get() == Status.FAILED) return false;
        double target = Math.max(0, Math.min(seconds, duration.get()));
        try {
            player.seek(target);
            position.set(target);
            return true;
        } catch (RuntimeException | LinkageError failure) {
            error.set(message(failure));
            return false;
        }
    }

    private static double finiteSeconds(double seconds) {
        return Double.isFinite(seconds) && seconds > 0 ? seconds : 0;
    }

    /** Returns elapsed seconds in the selected track, or zero while unavailable. */
    public double position() { return position.get(); }
    /** Observes elapsed time without granting external mutation. */
    public ReadOnlyDoubleProperty positionProperty() { return position.getReadOnlyProperty(); }
    /** Returns the track's total seconds, or zero until its duration is known. */
    public double duration() { return duration.get(); }
    /** Observes duration changes from the native media player. */
    public ReadOnlyDoubleProperty durationProperty() { return duration.getReadOnlyProperty(); }

    /** Returns the current player volume from zero to one. */
    public double volume() { return volume.get(); }
    /** Observes volume without granting external mutation of the property. */
    public ReadOnlyDoubleProperty volumeProperty() { return volume.getReadOnlyProperty(); }
    /** Returns the current audio lifecycle state. */
    public Status status() { return status.get(); }
    /** Observes audio lifecycle state independently of game state. */
    public ReadOnlyObjectProperty<Status> statusProperty() { return status.getReadOnlyProperty(); }
    /** Returns the latest nonfatal error details, or an empty string when there are none. */
    public String error() { return error.get(); }
    /** Observes nonfatal error details for inline presentation. */
    public ReadOnlyStringProperty errorProperty() { return error.getReadOnlyProperty(); }
    /** Null until a file has been successfully selected, and after closing. */
    public Path currentTrack() { return currentTrack; }

    /** Idempotent shutdown; a cancelled window-close request must not call this method. */
    @Override
    public void close() {
        checkThread.run();
        if (status.get() == Status.CLOSED) return;
        Playback previous = player;
        player = null;
        position.set(0);
        duration.set(0);
        playbackRequested.set(false);
        currentTrack = null;
        currentIndex.set(-1);
        status.set(Status.CLOSED);
        dispose(previous);
    }

    private void checkOpen() {
        checkThread.run();
        if (status.get() == Status.CLOSED) throw new IllegalStateException("Music service is closed");
    }

    private void fail(Playback failed, String message) {
        if (player != failed) return;
        boolean resume = playbackRequested.get();
        if (currentTrack != null) failedTracks.add(currentTrack);
        player = null;
        position.set(0);
        duration.set(0);
        playbackRequested.set(false);
        error.set(message == null || message.isBlank() ? "Unable to play this MP3 file." : message);
        status.set(Status.FAILED);
        dispose(failed);
        // A recovery chain visits each failed path at most once, including asynchronous errors.
        if (resume && !advancing && !tracks.isEmpty()) advance(1, true);
    }

    private void dispose(Playback previous) {
        if (previous == null) return;
        try {
            previous.dispose();
        } catch (RuntimeException | LinkageError failure) {
            // A bonus feature's cleanup failure must never prevent application shutdown.
            error.set(message(failure));
        }
    }

    private static String message(Throwable failure) {
        return "Music unavailable: " + (failure.getMessage() == null
                ? failure.getClass().getSimpleName() : failure.getMessage());
    }
}

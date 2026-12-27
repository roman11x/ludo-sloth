package Controller.music;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.ListChangeListener;
import javafx.util.Duration;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Restores metadata without autoplay, and saves immutable snapshots on one background worker.
 * All service/property access stays on JavaFX; files never run on the game/UI thread. Closing
 * flushes pending edits with a bounded wait, then disconnects. This component never references Game.
 */
public final class MusicSettingsController implements AutoCloseable {
    private final MusicService music;
    private final Supplier<MusicSettingsFile.LoadResult> read;
    private final Function<MusicSettingsFile.Settings, MusicSettingsFile.SaveResult> write;
    private final ExecutorService io;
    private final Executor ui;
    private final MusicLibrary library;
    // Accessed only by the serial worker; includes imports whose UI callback has not run yet.
    private final ArrayList<Path> importedOnWorker = new ArrayList<>();
    private final ReadOnlyBooleanWrapper importing = new ReadOnlyBooleanWrapper(false);
    private final ReadOnlyBooleanWrapper loaded = new ReadOnlyBooleanWrapper(false);
    private final ReadOnlyStringWrapper error = new ReadOnlyStringWrapper("");
    private final CompletableFuture<MusicSettingsFile.LoadResult> initialRead = new CompletableFuture<>();
    private final PauseTransition delay = new PauseTransition(Duration.millis(250));
    private final ListChangeListener<Path> tracksChanged = change -> edited(false);
    // A value-change listener observes every edit even when no view reads the restored property.
    private final ChangeListener<Number> volumeChanged = (observable, before, now) -> edited(true);
    private boolean restoring;
    private boolean volumeEdited;
    private boolean dirty;
    private boolean closed;
    private long revision;
    private int pendingImports;
    private String storageError = "";
    private String libraryError = "";
    private record ReadOutcome(MusicSettingsFile.LoadResult result, String importError) { }

    public MusicSettingsController(MusicService music, MusicSettingsFile file) {
        this(music, file, null);
    }

    /** Production uses a library; the two-argument form remains useful for metadata-only callers. */
    public MusicSettingsController(MusicService music, MusicSettingsFile file, MusicLibrary library) {
        this(music, Objects.requireNonNull(file, "file")::load, file::save,
                Executors.newSingleThreadExecutor(work -> {
                    Thread thread = new Thread(work, "music settings");
                    thread.setDaemon(true);
                    return thread;
                }), Platform::runLater, library);
    }

    /** A serial worker and explicit I/O functions let tests control slow/failing storage. */
    MusicSettingsController(MusicService music, Supplier<MusicSettingsFile.LoadResult> read,
                            Function<MusicSettingsFile.Settings, MusicSettingsFile.SaveResult> write,
                            ExecutorService io, Executor ui) {
        this(music, read, write, io, ui, null);
    }

    MusicSettingsController(MusicService music, Supplier<MusicSettingsFile.LoadResult> read,
                            Function<MusicSettingsFile.Settings, MusicSettingsFile.SaveResult> write,
                            ExecutorService io, Executor ui, MusicLibrary library) {
        this.music = Objects.requireNonNull(music, "music");
        this.read = Objects.requireNonNull(read, "read");
        this.write = Objects.requireNonNull(write, "write");
        this.io = Objects.requireNonNull(io, "io");
        this.ui = Objects.requireNonNull(ui, "ui");
        this.library = library;
        music.tracks().addListener(tracksChanged);
        music.volumeProperty().addListener(volumeChanged);
        delay.setOnFinished(event -> savePending());
        try {
            io.execute(() -> {
                ReadOutcome result;
                try { result = readWithLibrary(); }
                catch (RuntimeException | LinkageError failure) { result = new ReadOutcome(failedRead(failure), ""); }
                initialRead.complete(result.result());
                ReadOutcome answer = result;
                post(() -> restore(answer));
            });
        } catch (RuntimeException failure) {
            var result = failedRead(failure);
            initialRead.complete(result);
            restore(new ReadOutcome(result, ""));
        }
    }

    private ReadOutcome readWithLibrary() {
        MusicSettingsFile.LoadResult result = Objects.requireNonNull(read.get());
        if (library == null || !result.succeeded()) return new ReadOutcome(result, "");
        MusicLibrary.ImportResult migration = library.importTracks(result.settings().tracks());
        var relocated = new MusicSettingsFile.Settings(migration.restoredTracks(), result.settings().volume());
        String message = result.error();
        if (!relocated.equals(result.settings())) {
            // Publish migrated paths on the worker too, so closing before the UI callback cannot
            // leave successful copies dependent on the original files in the next session.
            var saved = writeSafely(relocated);
            if (!saved.saved()) message = saved.error();
        }
        return new ReadOutcome(new MusicSettingsFile.LoadResult(relocated, message), migration.error());
    }

    private void restore(ReadOutcome outcome) {
        if (closed || music.status() == MusicService.Status.CLOSED) return;
        MusicSettingsFile.LoadResult result = outcome.result();
        restoring = true;
        try {
            // Additions made during loading follow the saved list; a playing track stays playing.
            var combined = combine(result.settings(), snapshot(), volumeEdited);
            music.restorePlaylist(combined.tracks());
            music.setVolume(combined.volume());
        } finally {
            restoring = false;
        }
        storageError = result.error();
        libraryError = outcome.importError();
        updateError();
        loaded.set(true);
        if (dirty) delay.playFromStart();
    }

    private void edited(boolean volume) {
        if (restoring || closed || music.status() == MusicService.Status.CLOSED) return;
        volumeEdited |= volume;
        dirty = true;
        revision++;
        // Never publish default/partial settings before the original file has been read.
        if (loaded.get()) delay.playFromStart();
    }

    private MusicSettingsFile.Settings snapshot() {
        return new MusicSettingsFile.Settings(music.tracks(), music.volume());
    }

    private void savePending() {
        if ((!dirty && pendingImports == 0) || music.status() == MusicService.Status.CLOSED) return;
        boolean hasEdits = dirty;
        var request = snapshot();
        boolean mergeInitial = !loaded.get();
        boolean changedVolume = volumeEdited;
        long version = revision;
        try {
            io.execute(() -> {
                var settings = request;
                if (mergeInitial) {
                    // Shutdown can occur before the UI received the load result. The serial worker
                    // has finished reading it, so merge without waiting for a JavaFX callback.
                    var original = initialRead.getNow(new MusicSettingsFile.LoadResult(
                            MusicSettingsFile.DEFAULTS, ""));
                    settings = combine(original.settings(), request, changedVolume);
                }
                if (!importedOnWorker.isEmpty()) {
                    var paths = new LinkedHashSet<>(settings.tracks());
                    paths.addAll(importedOnWorker);
                    settings = new MusicSettingsFile.Settings(new ArrayList<>(paths), settings.volume());
                }
                if (!hasEdits && importedOnWorker.isEmpty()) return;
                MusicSettingsFile.SaveResult result = writeSafely(settings);
                MusicSettingsFile.SaveResult answer = result;
                post(() -> saved(version, answer));
            });
        } catch (RuntimeException failure) {
            saved(version, new MusicSettingsFile.SaveResult(false,
                    message("Could not save music settings", failure)));
        }
    }

    private void saved(long version, MusicSettingsFile.SaveResult result) {
        if (closed || version != revision) return;
        if (result.saved()) {
            dirty = false;
            storageError = "";
        } else {
            storageError = result.error() + " Changes still apply for this session; they could not be saved.";
        }
        updateError();
    }

    /** Imports selected files on the same worker as settings; no copy or file probes run on JavaFX. */
    public void importTracks(java.util.List<Path> selected) {
        if (closed || music.status() == MusicService.Status.CLOSED) return;
        var sources = java.util.List.copyOf(selected);
        if (sources.isEmpty()) return;
        if (library == null) { music.addTracks(sources); return; }
        pendingImports++;
        importing.set(true);
        try {
            io.execute(() -> {
                MusicLibrary.ImportResult result;
                try { result = library.importTracks(sources); }
                catch (RuntimeException | LinkageError failure) {
                    result = new MusicLibrary.ImportResult(sources.stream().map(source ->
                            new MusicLibrary.TrackResult(source, null, message("Could not import music", failure))).toList());
                }
                for (Path stored : result.storedTracks()) {
                    if (!importedOnWorker.contains(stored)) importedOnWorker.add(stored);
                }
                MusicLibrary.ImportResult answer = result;
                post(() -> imported(answer));
            });
        } catch (RuntimeException failure) {
            pendingImports--;
            importing.set(pendingImports > 0);
            libraryError = message("Could not import music", failure);
            updateError();
        }
    }

    private void imported(MusicLibrary.ImportResult result) {
        if (closed || music.status() == MusicService.Status.CLOSED) return;
        pendingImports--;
        importing.set(pendingImports > 0);
        libraryError = result.error();
        updateError();
        if (!result.storedTracks().isEmpty()) {
            var paths = new LinkedHashSet<>(music.tracks());
            paths.addAll(result.storedTracks());
            music.restorePlaylist(new ArrayList<>(paths));
        }
    }

    private MusicSettingsFile.SaveResult writeSafely(MusicSettingsFile.Settings snapshot) {
        try { return Objects.requireNonNull(write.apply(snapshot)); }
        catch (RuntimeException | LinkageError failure) {
            return new MusicSettingsFile.SaveResult(false, message("Could not save music settings", failure));
        }
    }

    private void updateError() {
        error.set(storageError.isBlank() ? libraryError : libraryError.isBlank()
                ? storageError : storageError + " " + libraryError);
    }

    private static MusicSettingsFile.Settings combine(MusicSettingsFile.Settings original,
                                                      MusicSettingsFile.Settings current, boolean changedVolume) {
        var tracks = new LinkedHashSet<>(original.tracks());
        tracks.addAll(current.tracks());
        return new MusicSettingsFile.Settings(new ArrayList<>(tracks),
                changedVolume ? current.volume() : original.volume());
    }

    private void post(Runnable action) {
        try { ui.execute(action); }
        catch (RuntimeException ignored) {
            // JavaFX may already be shutting down. Disk work must never depend on its callbacks.
        }
    }

    public boolean isLoaded() { return loaded.get(); }
    public ReadOnlyBooleanProperty loadedProperty() { return loaded.getReadOnlyProperty(); }
    public String error() { return error.get(); }
    public ReadOnlyStringProperty errorProperty() { return error.getReadOnlyProperty(); }
    public boolean isImporting() { return importing.get(); }
    public ReadOnlyBooleanProperty importingProperty() { return importing.getReadOnlyProperty(); }

    /** Called on JavaFX after exit was accepted, before the service itself is closed. */
    @Override public void close() {
        if (closed) return;
        music.tracks().removeListener(tracksChanged);
        music.volumeProperty().removeListener(volumeChanged);
        delay.stop();
        closed = true;
        savePending();
        io.shutdown();
        try {
            if (!io.awaitTermination(1, TimeUnit.SECONDS)) io.shutdownNow();
        } catch (InterruptedException interrupted) {
            io.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    private static MusicSettingsFile.LoadResult failedRead(Throwable failure) {
        return new MusicSettingsFile.LoadResult(MusicSettingsFile.DEFAULTS,
                message("Could not load music settings", failure));
    }

    private static String message(String action, Throwable failure) {
        String detail = failure.getMessage();
        return action + ": " + (detail == null || detail.isBlank() ? failure.getClass().getSimpleName() : detail);
    }
}

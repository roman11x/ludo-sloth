package Controller.music;

import Model.music.MusicSettingsFile;

import Model.music.MusicLibrary;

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
import java.util.concurrent.atomic.AtomicReference;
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
    // Completed copies, including imports whose UI callback has not run yet; safe for close fallback.
    private final java.util.concurrent.CopyOnWriteArrayList<Path> importedOnWorker = new java.util.concurrent.CopyOnWriteArrayList<>();
    private final java.util.concurrent.ConcurrentMap<Path, Path> ownedSources = new java.util.concurrent.ConcurrentHashMap<>();
    private final java.util.concurrent.atomic.AtomicLong playlistOperation = new java.util.concurrent.atomic.AtomicLong();
    private final java.util.concurrent.ConcurrentMap<Path, Long> removedAt = new java.util.concurrent.ConcurrentHashMap<>();
    private final Object writeLock = new Object();
    private volatile boolean metadataAvailable;
    private final ReadOnlyBooleanWrapper importing = new ReadOnlyBooleanWrapper(false);
    private final ReadOnlyBooleanWrapper loaded = new ReadOnlyBooleanWrapper(false);
    private final ReadOnlyStringWrapper error = new ReadOnlyStringWrapper("");
    private final AtomicReference<MusicSettingsFile.LoadResult> initialRead = new AtomicReference<>(
            new MusicSettingsFile.LoadResult(MusicSettingsFile.DEFAULTS, ""));
    private final PauseTransition delay = new PauseTransition(Duration.millis(250));
    private final ListChangeListener<Path> tracksChanged = change -> edited(false);
    // A value-change listener observes every edit even when no view reads the restored property.
    private final ChangeListener<Number> volumeChanged = (observable, before, now) -> edited(true);
    private final java.util.List<java.util.concurrent.Future<?>> importTasks = new ArrayList<>();
    private final Object migrationLock = new Object();
    private Thread migrationThread;
    private volatile boolean closing;
    private boolean restoring;
    private boolean volumeEdited;
    private boolean dirty;
    private boolean closed;
    private long revision;
    private int pendingImports;
    private String storageError = "";
    private String libraryError = "";
    private record ReadOutcome(MusicSettingsFile.LoadResult result, String importError) { }

    /** Coordinates background restoration, imports and autosaves for the application-owned player. */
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
                initialRead.set(result.result());
                metadataAvailable = true;
                ReadOutcome answer = result;
                post(() -> restore(answer));
            });
        } catch (RuntimeException failure) {
            var result = failedRead(failure);
            initialRead.set(result);
            metadataAvailable = true;
            restore(new ReadOutcome(result, ""));
        }
    }

    private ReadOutcome readWithLibrary() {
        MusicSettingsFile.LoadResult result = Objects.requireNonNull(read.get());
        if (library == null || !result.succeeded()) return new ReadOutcome(result, "");
        initialRead.set(result); // Metadata is available even if migration must be cancelled.
        metadataAvailable = true;
        synchronized (migrationLock) { migrationThread = Thread.currentThread(); }
        MusicLibrary.ImportResult migration;
        try {
            if (closing) Thread.currentThread().interrupt();
            migration = library.importTracks(result.settings().tracks(), resultEntry -> completedOnWorker(resultEntry, 0));
        } finally {
            synchronized (migrationLock) { migrationThread = null; Thread.interrupted(); }
        }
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
        boolean finalSave = closed;
        var request = snapshot();
        boolean mergeInitial = !loaded.get();
        boolean changedVolume = volumeEdited;
        long version = revision;
        try {
            io.execute(() -> {
                var settings = settingsWithCompletedImports(request, mergeInitial, changedVolume);
                if (!hasEdits && importedOnWorker.isEmpty()) return;
                MusicSettingsFile.SaveResult result = writeSafely(settings, finalSave);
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
        long operation = playlistOperation.incrementAndGet();
        pendingImports++;
        importing.set(true);
        try {
            importTasks.removeIf(java.util.concurrent.Future::isDone);
            importTasks.add(io.submit(() -> {
                MusicLibrary.ImportResult result;
                try { result = library.importTracks(sources, entry -> completedOnWorker(entry, operation)); }
                catch (RuntimeException | LinkageError failure) {
                    result = new MusicLibrary.ImportResult(sources.stream().map(source ->
                            new MusicLibrary.TrackResult(source, null, message("Could not import music", failure))).toList());
                }
                MusicLibrary.ImportResult answer = result;
                post(() -> imported(answer));
            }));
        } catch (RuntimeException failure) {
            pendingImports--;
            importing.set(pendingImports > 0);
            libraryError = message("Could not import music", failure);
            updateError();
        }
    }

    private void completedOnWorker(MusicLibrary.TrackResult result, long operation) {
        if (result.stored() != null && removedAt.getOrDefault(result.stored(), -1L) <= operation) {
            removedAt.remove(result.stored());
            ownedSources.put(result.source(), result.stored());
            importedOnWorker.addIfAbsent(result.stored());
        }
    }

    /** Removes a playlist entry, retaining its audio file for other sessions or later re-import. */
    public void removeTrack(Path path) {
        if (closed || !music.removeTrack(path)) return;
        Path normalized = path.toAbsolutePath().normalize();
        removedAt.put(normalized, playlistOperation.incrementAndGet());
        importedOnWorker.remove(normalized);
        libraryError = "";
        updateError();
    }

    private void imported(MusicLibrary.ImportResult result) {
        if (closed || music.status() == MusicService.Status.CLOSED) return;
        pendingImports--;
        importing.set(pendingImports > 0);
        libraryError = result.error();
        updateError();
        if (!result.storedTracks().isEmpty()) {
            var paths = new LinkedHashSet<>(music.tracks());
            result.storedTracks().stream().filter(path -> !removedAt.containsKey(path)).forEach(paths::add);
            music.restorePlaylist(new ArrayList<>(paths));
        }
    }

    private MusicSettingsFile.Settings settingsWithCompletedImports(MusicSettingsFile.Settings request,
                                                                    boolean mergeInitial, boolean changedVolume) {
        var settings = mergeInitial ? combine(initialRead.get().settings(), request, changedVolume) : request;
        var paths = new LinkedHashSet<Path>();
        for (Path path : settings.tracks()) paths.add(ownedSources.getOrDefault(path, path));
        paths.addAll(importedOnWorker);
        paths.removeIf(removedAt::containsKey);
        return new MusicSettingsFile.Settings(new ArrayList<>(paths), settings.volume());
    }

    private MusicSettingsFile.SaveResult writeSafely(MusicSettingsFile.Settings snapshot) {
        return writeSafely(snapshot, false);
    }

    private MusicSettingsFile.SaveResult writeSafely(MusicSettingsFile.Settings snapshot, boolean finalSave) {
        synchronized (writeLock) {
            // A late copy/migration must not overwrite the final close snapshot.
            if (closing && !finalSave) return new MusicSettingsFile.SaveResult(false, "Application is closing");
            try { return Objects.requireNonNull(write.apply(snapshot)); }
            catch (RuntimeException | LinkageError failure) {
                return new MusicSettingsFile.SaveResult(false, message("Could not save music settings", failure));
            }
        }
    }

    private void saveWithoutWaitingForCopy(MusicSettingsFile.Settings request,
                                           boolean mergeInitial, boolean changedVolume) {
        if (!metadataAvailable) return; // Never replace preferences whose contents are still unknown.
        ExecutorService finalWriter = Executors.newSingleThreadExecutor(work -> {
            Thread thread = new Thread(work, "music final save"); thread.setDaemon(true); return thread;
        });
        finalWriter.execute(() -> writeSafely(settingsWithCompletedImports(request, mergeInitial, changedVolume), true));
        finalWriter.shutdown();
        try { if (!finalWriter.awaitTermination(1, TimeUnit.SECONDS)) finalWriter.shutdownNow(); }
        catch (InterruptedException interrupted) { finalWriter.shutdownNow(); Thread.currentThread().interrupt(); }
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

    /** Returns whether initial metadata restoration has reached the JavaFX thread. */
    public boolean isLoaded() { return loaded.get(); }
    /** Observes completion of initial metadata restoration without allowing callers to mutate it. */
    public ReadOnlyBooleanProperty loadedProperty() { return loaded.getReadOnlyProperty(); }
    /** Returns the latest nonfatal error details, or an empty string when there are none. */
    public String error() { return error.get(); }
    /** Observes nonfatal error details for inline presentation. */
    public ReadOnlyStringProperty errorProperty() { return error.getReadOnlyProperty(); }
    /** Returns whether one or more import requests remain outstanding. */
    public boolean isImporting() { return importing.get(); }
    /** Observes background import activity without allowing callers to mutate it. */
    public ReadOnlyBooleanProperty importingProperty() { return importing.getReadOnlyProperty(); }

    /** Called on JavaFX after exit was accepted, before the service itself is closed. */
    @Override public void close() {
        if (closed) return;
        music.tracks().removeListener(tracksChanged);
        music.volumeProperty().removeListener(volumeChanged);
        delay.stop();
        boolean needsSave = dirty || pendingImports > 0;
        var finalSnapshot = snapshot();
        boolean mergeInitial = !loaded.get();
        boolean changedVolume = volumeEdited;
        closed = true;
        closing = true;
        // Cancel copies, not the save queued behind them. Per-file successes are already recorded.
        importTasks.forEach(task -> task.cancel(true));
        synchronized (migrationLock) {
            if (migrationThread != null) migrationThread.interrupt();
        }
        savePending();
        io.shutdown();
        try {
            if (!io.awaitTermination(1, TimeUnit.SECONDS)) {
                io.shutdownNow();
                // Some native file reads ignore interruption. Save completed work on a separate
                // worker instead of cancelling the final save behind the blocked second file.
                if (needsSave) saveWithoutWaitingForCopy(finalSnapshot, mergeInitial, changedVolume);
            }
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

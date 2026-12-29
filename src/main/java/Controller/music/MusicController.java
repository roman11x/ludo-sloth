package Controller.music;

import View.music.MusicPlayerView;
import javafx.beans.InvalidationListener;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/** Wires the persistent music bar to the application's one MusicService, never to Game. */
public final class MusicController implements AutoCloseable {
    private final MusicService music;
    private final MusicPlayerView view;
    private final Function<Window, List<Path>> chooseFiles;
    private final MusicSettingsController settings;
    private final InvalidationListener changed = observable -> refresh();
    private final InvalidationListener timeChanged = observable -> refreshProgress();
    private final ListChangeListener<Path> tracksChanged = change -> refresh();
    private boolean refreshing;
    private boolean closed;
    private String inputError = "";

    /** Connects the music view to one application-owned service and optional persistence. */
    public MusicController(MusicService music, MusicPlayerView view) {
        this(music, view, MusicController::chooseMp3Files, null);
    }

    /** Connects the music view to one application-owned service and optional persistence. */
    public MusicController(MusicService music, MusicPlayerView view, MusicSettingsController settings) {
        this(music, view, MusicController::chooseMp3Files, Objects.requireNonNull(settings, "settings"));
    }

    MusicController(MusicService music, MusicPlayerView view, Function<Window, List<Path>> chooseFiles) {
        this(music, view, chooseFiles, null);
    }

    MusicController(MusicService music, MusicPlayerView view, Function<Window, List<Path>> chooseFiles,
                    MusicSettingsController settings) {
        this.music = Objects.requireNonNull(music, "music");
        this.view = Objects.requireNonNull(view, "view");
        this.chooseFiles = Objects.requireNonNull(chooseFiles, "chooseFiles");
        this.settings = settings;
        view.setTracks(music.tracks());
        view.setOnPrevious(() -> act(music::previous));
        view.setOnNext(() -> act(music::next));
        view.setOnPlayPause(() -> act(() -> {
            if (music.isPlaybackRequested()) music.pause();
            else music.play();
        }));
        view.setOnAdd(() -> act(this::addFiles));
        view.setOnTrackSelected(file -> act(() -> {
            if (music.load(file)) music.play();
        }));
        view.setOnRemove(path -> act(() -> {
            if (settings != null) settings.removeTrack(path);
            else music.removeTrack(path);
        }));
        view.setOnVolumeChanged(value -> {
            if (!refreshing) act(() -> music.setVolume(value / 100));
        });
        view.setOnSeek(seconds -> act(() -> music.seek(seconds)));
        music.positionProperty().addListener(timeChanged);
        music.durationProperty().addListener(timeChanged);
        music.statusProperty().addListener(changed);
        music.currentIndexProperty().addListener(changed);
        music.playbackRequestedProperty().addListener(changed);
        music.volumeProperty().addListener(changed);
        music.errorProperty().addListener(changed);
        music.tracks().addListener(tracksChanged);
        if (settings != null) {
            settings.loadedProperty().addListener(changed);
            settings.errorProperty().addListener(changed);
            settings.importingProperty().addListener(changed);
        }
        refresh();
    }

    private void addFiles() {
        Window owner = view.getRoot().getScene() == null ? null : view.getRoot().getScene().getWindow();
        List<Path> selected = chooseFiles.apply(owner);
        if (selected != null && !selected.isEmpty()) {
            if (settings != null) settings.importTracks(selected);
            else music.addTracks(selected);
        }
    }

    private static List<Path> chooseMp3Files(Window owner) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Add background music");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("MP3 audio", "*.mp3", "*.MP3"));
        List<File> selected = chooser.showOpenMultipleDialog(owner);
        return selected == null ? List.of() : selected.stream().map(File::toPath).toList();
    }

    private void act(Runnable action) {
        if (closed) return;
        inputError = "";
        try {
            action.run();
        } catch (RuntimeException | LinkageError failure) {
            inputError = "Music unavailable: " + (failure.getMessage() == null
                    ? failure.getClass().getSimpleName() : failure.getMessage());
        }
        refresh();
    }

    private void refresh() {
        if (closed) return;
        refreshing = true;
        try {
            boolean noMusic = music.tracks().isEmpty() && music.currentTrack() == null;
            String state = switch (music.status()) {
                case EMPTY -> "Add MP3 files to begin";
                case LOADING -> "Loading…";
                case READY -> "Ready";
                case PLAYING -> "Playing";
                case PAUSED -> "Paused";
                case ENDED -> "Playback finished";
                case FAILED -> "Audio unavailable";
                case CLOSED -> "Closed";
            };
            if (music.status() == MusicService.Status.EMPTY && !noMusic) state = "Choose Play to begin";
            if (music.status() == MusicService.Status.EMPTY && settings != null && !settings.isLoaded()) {
                state = "Restoring music settings…";
            }
            if (settings != null && settings.isImporting()) state = "Importing MP3…";
            view.showTrack(music.currentTrack(), music.currentIndex(), state, music.tracks().size());
            view.showControls(!noMusic, !music.tracks().isEmpty(), music.isPlaybackRequested(),
                    music.status() == MusicService.Status.CLOSED);
            view.showVolume(music.volume());
            refreshProgress();
            String message = music.error();
            if (settings != null && !settings.error().isBlank()) {
                message = message.isBlank() ? settings.error() : message + " " + settings.error();
            }
            view.showError(inputError.isBlank() ? message : inputError);
        } finally {
            refreshing = false;
        }
    }

    private void refreshProgress() {
        if (!closed) view.showProgress(music.position(), music.duration(),
                music.status() != MusicService.Status.LOADING && music.status() != MusicService.Status.CLOSED);
    }

    /** Disconnecting a view does not stop the application-owned player. */
    @Override public void close() {
        if (closed) return;
        closed = true;
        music.positionProperty().removeListener(timeChanged);
        music.durationProperty().removeListener(timeChanged);
        music.statusProperty().removeListener(changed);
        music.currentIndexProperty().removeListener(changed);
        music.playbackRequestedProperty().removeListener(changed);
        music.volumeProperty().removeListener(changed);
        music.errorProperty().removeListener(changed);
        music.tracks().removeListener(tracksChanged);
        if (settings != null) {
            settings.loadedProperty().removeListener(changed);
            settings.errorProperty().removeListener(changed);
            settings.importingProperty().removeListener(changed);
        }
        view.setOnPrevious(null);
        view.setOnNext(null);
        view.setOnPlayPause(null);
        view.setOnAdd(null);
        view.setOnVolumeChanged(null);
        view.setOnSeek(null);
        view.setOnTrackSelected(null);
        view.setOnRemove(null);
        view.setTracks(FXCollections.emptyObservableList());
        view.showControls(false, false, false, true);
    }
}

package View.music;

import View.material.MaterialButton;
import View.material.MaterialToggleButton;
import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.shape.SVGPath;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.Slider;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.nio.file.Path;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

/** Compact application-wide controls. This view never creates or owns an audio player. */
public final class MusicPlayerView {
    private final VBox root = new VBox(6);
    private final Label track = new Label("Background music");
    private final Label status = new Label("Add MP3 files to begin");
    private final Label error = new Label();
    private static final String PLAY_ICON = "M5 3 L19 12 L5 21 Z";
    private static final String PAUSE_ICON = "M5 3 H10 V21 H5 Z M14 3 H19 V21 H14 Z";
    private final Button previous = iconButton("Previous song", "music-previous",
            "M4 3 H7 V21 H4 Z M20 3 L8 12 L20 21 Z");
    private final Button play = iconButton("Play music", "music-play", PLAY_ICON, "ludo-button-primary");
    private final Button next = iconButton("Next song", "music-next",
            "M17 3 H20 V21 H17 Z M4 3 L16 12 L4 21 Z");
    private final Button add = button("Add MP3", "music-add", "ludo-button-secondary");
    private final ToggleButton playlistToggle = new MaterialToggleButton("Playlist (0)", "music-button");
    private final Slider volume = new Slider(0, 100, 50);
    private final Slider progress = new Slider(0, 1, 0);
    private final Label time = new Label("0:00 / 0:00");
    private final Button volumeButton = iconButton("Volume", "music-volume-button",
            "M3 9 H7 L12 4 V20 L7 15 H3 Z M15 7 L17 5 L21 9 V15 L17 19 L15 17 L18 14 V10 Z");
    private final HBox volumeGroup = new HBox(6);
    private boolean updatingProgress;
    private DoubleConsumer onSeek;
    private final ListView<Path> playlist = new ListView<>();
    private final Button playSelected = button("Play selected", "music-play-selected");
    private final Button remove = button("Remove song", "music-remove");
    private final HBox playlistBox = new HBox(8, playlist, new VBox(6, playSelected, remove));
    private DoubleConsumer onVolume;
    private Consumer<Path> onSelect;
    private Consumer<Path> onRemove;
    private int displayedIndex = -2;
    private Path displayedTrack;

    /** Builds persistent playback controls without creating an audio player. */
    public MusicPlayerView() {
        root.setId("music-player");
        root.getStyleClass().add("music-player");
        track.setId("music-track");
        track.getStyleClass().addAll("music-track", "md-title-medium");
        track.setMinWidth(0);
        track.setMaxWidth(Double.MAX_VALUE);
        status.setId("music-status");
        status.getStyleClass().addAll("music-status", "md-body-medium");
        status.setMinWidth(0);
        VBox title = new VBox(2, track, status);
        title.setMinWidth(0);
        HBox.setHgrow(title, Priority.ALWAYS);
        playlistToggle.setId("music-playlist-toggle");
        playlistToggle.setMinWidth(Button.USE_PREF_SIZE);

        HBox header = new HBox(8, title, playlistToggle, add);
        header.setAlignment(Pos.CENTER_LEFT);

        volume.setId("music-volume");
        volume.getStyleClass().add("music-volume");
        volume.setAccessibleText("Music volume");
        volume.setMinWidth(60);
        volume.setBlockIncrement(5);
        volume.setMaxWidth(100);
        volume.setPrefWidth(100);
        HBox.setHgrow(volume, Priority.NEVER);
        volume.setTooltip(new Tooltip("Music volume: 50%"));
        volumeGroup.getChildren().addAll(volumeButton, volume);
        volumeGroup.setId("music-volume-group");
        volumeGroup.setAlignment(Pos.CENTER_LEFT);
        setVolumeExpanded(false);
        volumeGroup.setOnMouseEntered(event -> setVolumeExpanded(true));
        volumeGroup.setOnMouseExited(event -> refreshVolumeVisibility());
        volumeButton.setOnAction(event -> setVolumeExpanded(true));
        javafx.beans.value.ChangeListener<Boolean> volumeFocus = (obs, before, focused) -> {
            if (focused) setVolumeExpanded(true);
            else javafx.application.Platform.runLater(this::refreshVolumeVisibility);
        };
        volumeButton.focusedProperty().addListener(volumeFocus);
        volume.focusedProperty().addListener(volumeFocus);
        volume.pressedProperty().addListener((obs, before, now) -> refreshVolumeVisibility());
        time.setId("music-time");
        time.getStyleClass().addAll("music-status", "md-label-large");
        time.setMinWidth(Label.USE_PREF_SIZE);
        HBox controls = new HBox(8, previous, play, next, volumeGroup, time);
        controls.setAlignment(Pos.CENTER_LEFT);
        progress.setId("music-progress");
        progress.getStyleClass().addAll("music-volume", "music-progress");
        progress.setAccessibleText("Song progress in seconds");
        progress.setBlockIncrement(5);
        progress.setMinWidth(0);
        progress.setMaxWidth(Double.MAX_VALUE);
        progress.setDisable(true);
        progress.valueProperty().addListener((obs, before, now) -> {
            paintProgress();
            if (!updatingProgress && !progress.isValueChanging()) seekFromSlider();
        });
        progress.valueChangingProperty().addListener((obs, before, changing) -> {
            if (!updatingProgress && !changing) seekFromSlider();
        });
        volume.valueProperty().addListener((observable, oldValue, value) -> {
            if (onVolume != null) onVolume.accept(value.doubleValue());
        });

        playlist.setId("music-playlist");
        playlist.getStyleClass().add("music-playlist");
        playlist.setAccessibleText("Background music playlist");
        playlist.setPlaceholder(new Label("No songs yet. Choose Add MP3."));
        playlist.setPrefHeight(104);
        playlist.setMinWidth(0);
        HBox.setHgrow(playlist, Priority.ALWAYS);
        playlist.setMinHeight(80);
        playlist.setCellFactory(list -> new ListCell<>() {
            { getStyleClass().add("md-body-medium"); }
            @Override protected void updateItem(Path item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getFileName().toString());
                setTooltip(empty || item == null ? null : new Tooltip(item.toString()));
            }
        });
        remove.disableProperty().bind(playlist.getSelectionModel().selectedItemProperty().isNull().or(playlist.disabledProperty()));
        remove.setTooltip(new Tooltip("Remove the selected song from the playlist"));
        remove.setOnAction(event -> removeSelectedTrack());
        playSelected.disableProperty().bind(playlist.getSelectionModel().selectedItemProperty().isNull().or(playlist.disabledProperty()));
        playSelected.setOnAction(event -> selectTrack());
        playlist.setOnMouseClicked(event -> {
            if (event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2) selectTrack();
        });
        playlist.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER) {
                selectTrack();
                event.consume();
            } else if (event.getCode() == KeyCode.DELETE || event.getCode() == KeyCode.BACK_SPACE) {
                remove.fire();
                event.consume();
            }
        });
        playlistBox.setId("music-playlist-panel");
        playlistBox.visibleProperty().bind(playlistToggle.selectedProperty());
        playlistBox.managedProperty().bind(playlistBox.visibleProperty());

        error.setId("music-error");
        error.getStyleClass().addAll("music-error", "md-body-medium");
        error.setMinWidth(0);
        error.setMaxWidth(Double.MAX_VALUE);
        error.setVisible(false);
        error.managedProperty().bind(error.visibleProperty());
        root.getChildren().addAll(header, progress, controls, error, playlistBox);
    }

    private void setVolumeExpanded(boolean expanded) {
        volume.setVisible(expanded);
        volume.setManaged(expanded);
    }

    private void refreshVolumeVisibility() {
        setVolumeExpanded(volumeGroup.isHover() || volumeButton.isFocused()
                || volume.isFocused() || volume.isPressed());
    }

    private void paintProgress() {
        var line = progress.lookup(".track");
        if (line == null) return;
        double fraction = progress.getMax() > 0 ? 100 * progress.getValue() / progress.getMax() : 0;
        String stop = String.format(java.util.Locale.ROOT, "%.3f%%", fraction);
        line.setStyle("-fx-background-color: linear-gradient(to right, -md-primary 0%, -md-primary "
                + stop + ", -md-outline-variant " + stop + ", -md-outline-variant 100%);");
    }

    private void seekFromSlider() {
        if (!progress.isDisabled() && onSeek != null) onSeek.accept(progress.getValue());
    }

    /** Receives user-requested playback positions in seconds, after a drag or track click. */
    public void setOnSeek(DoubleConsumer action) { onSeek = action; }

    /** Updates the timeline without fighting a drag or feeding programmatic changes back as seeks. */
    public void showProgress(double elapsed, double total, boolean available) {
        double length = Double.isFinite(total) && total > 0 ? total : 0;
        double current = Double.isFinite(elapsed) ? Math.max(0, Math.min(elapsed, length)) : 0;
        time.setText(formatTime(current) + " / " + formatTime(length));
        progress.setDisable(!available || length == 0);
        if (progress.isValueChanging()) return;
        updatingProgress = true;
        try {
            progress.setMax(length > 0 ? length : 1);
            progress.setValue(current);
            paintProgress();
        } finally { updatingProgress = false; }
    }

    private static String formatTime(double seconds) {
        long value = (long) seconds;
        return value >= 3600 ? String.format(java.util.Locale.ROOT, "%d:%02d:%02d", value / 3600, value / 60 % 60, value % 60)
                : String.format(java.util.Locale.ROOT, "%d:%02d", value / 60, value % 60);
    }

    private static Button button(String text, String id, String... styles) {
        Button button = new MaterialButton(text, styles);
        button.setId(id);
        button.getStyleClass().add("music-button");
        button.setAccessibleText(text);
        button.setMinWidth(Button.USE_PREF_SIZE);
        return button;
    }

    private static Button iconButton(String description, String id, String path, String... styles) {
        Button button = button("", id, styles);
        SVGPath icon = new SVGPath();
        icon.setContent(path);
        icon.fillProperty().bind(button.textFillProperty());
        icon.setMouseTransparent(true);
        button.setGraphic(icon);
        button.setAccessibleText(description);
        button.setTooltip(new Tooltip(description));
        button.setPrefWidth(48);
        return button;
    }

    private void removeSelectedTrack() {
        Path selected = playlist.getSelectionModel().getSelectedItem();
        if (selected != null && onRemove != null) onRemove.accept(selected);
    }

    private void selectTrack() {
        Path selected = playlist.getSelectionModel().getSelectedItem();
        if (selected != null && onSelect != null) onSelect.accept(selected);
    }

    /** Returns the reusable root containing the player controls. */
    public Parent getRoot() { return root; }
    /** Displays the supplied read-only playlist without creating playback resources. */
    public void setTracks(ObservableList<Path> tracks) { playlist.setItems(tracks); }
    /** Installs or clears the previous-track action. */
    public void setOnPrevious(Runnable action) { previous.setOnAction(action == null ? null : e -> action.run()); }
    /** Installs or clears the play/pause action. */
    public void setOnPlayPause(Runnable action) { play.setOnAction(action == null ? null : e -> action.run()); }
    /** Installs or clears the next-track action. */
    public void setOnNext(Runnable action) { next.setOnAction(action == null ? null : e -> action.run()); }
    /** Installs or clears the native file selection action. */
    public void setOnAdd(Runnable action) { add.setOnAction(action == null ? null : e -> action.run()); }
    /** Receives volume slider edits in the range zero to one hundred. */
    public void setOnVolumeChanged(DoubleConsumer action) { onVolume = action; }
    /** Installs or clears the selected-entry removal action. */
    public void setOnRemove(Consumer<Path> action) { onRemove = action; }
    /** Receives an explicitly selected playlist path. */
    public void setOnTrackSelected(Consumer<Path> action) { onSelect = action; }

    /** Refreshes the current song and lifecycle label without disturbing manual row selection. */
    public void showTrack(Path file, int index, String state, int count) {
        if (!java.util.Objects.equals(displayedTrack, file)) {
            displayedTrack = file;
            updatingProgress = true;
            try { progress.setValueChanging(false); }
            finally { updatingProgress = false; }
        }
        track.setText(file == null ? "Background music" : file.getFileName().toString());
        track.setTooltip(file == null ? null : new Tooltip(file.toString()));
        track.setAccessibleText("Current track: " + (file == null ? "none" : file.getFileName()));
        status.setText(state);
        playlistToggle.setText("Playlist (" + count + ")");
        // Volume/status updates must not overwrite a row the user is selecting to play next.
        if (displayedIndex != index) {
            displayedIndex = index;
            playlist.getSelectionModel().select(index);
            if (index >= 0) playlist.scrollTo(index);
        }
    }

    /** Updates playback labels and availability without changing the model. */
    public void showControls(boolean hasMusic, boolean hasPlaylist, boolean playing, boolean closed) {
        String description = playing ? "Pause music" : "Play music";
        ((SVGPath) play.getGraphic()).setContent(playing ? PAUSE_ICON : PLAY_ICON);
        play.setAccessibleText(description);
        play.getTooltip().setText(description);
        play.setDisable(closed || !hasMusic);
        previous.setDisable(closed || !hasPlaylist);
        next.setDisable(closed || !hasPlaylist);
        add.setDisable(closed);
        volume.setDisable(closed);
        volumeButton.setDisable(closed);
        if (closed) progress.setDisable(true);
        playlistToggle.setDisable(closed);
        playlist.setDisable(closed);
    }

    /** Displays the service volume, expressed from zero to one. */
    public void showVolume(double value) {
        volume.setValue(value * 100);
        String description = "Music volume: " + Math.round(value * 100) + "%";
        volume.setAccessibleText(description);
        volume.getTooltip().setText(description);
        volumeButton.getTooltip().setText(description);
    }

    /** Errors stay in the bar, without modal dialogs that could interrupt a game turn. */
    public void showError(String message) {
        long importFailures = message.lines().filter(line -> line.contains("Could not import ")).count();
        String summary = importFailures > 1 ? importFailures + " songs could not be imported"
                : message.lines().findFirst().orElse("");
        error.setText(summary);
        error.setWrapText(false);
        error.setAccessibleText(message);
        error.setTooltip(message.isBlank() ? null : new Tooltip(message));
        error.setVisible(!message.isBlank());
    }
}

package View.music;

import View.material.MaterialButton;
import View.material.MaterialToggleButton;
import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.scene.Parent;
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
    private final Button previous = button("Previous", "music-previous");
    private final Button play = button("Play", "music-play", "ludo-button-primary");
    private final Button next = button("Next", "music-next");
    private final Button add = button("Add MP3", "music-add", "ludo-button-secondary");
    private final ToggleButton playlistToggle = new MaterialToggleButton("Playlist (0)", "music-button");
    private final Slider volume = new Slider(0, 100, 50);
    private final Label percent = new Label("50%");
    private final ListView<Path> playlist = new ListView<>();
    private final Button playSelected = button("Play selected", "music-play-selected");
    private final Button remove = button("Remove", "music-remove");
    private final HBox playlistBox = new HBox(8, playlist, new VBox(6, playSelected, remove));
    private DoubleConsumer onVolume;
    private Consumer<Path> onSelect;
    private Consumer<Path> onRemove;
    private int displayedIndex = -2;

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

        HBox header = new HBox(8, title, playlistToggle, add);
        header.setAlignment(Pos.CENTER_LEFT);

        volume.setId("music-volume");
        volume.getStyleClass().add("music-volume");
        volume.setAccessibleText("Music volume");
        volume.setMinWidth(60);
        volume.setPrefWidth(120);
        volume.setMaxWidth(180);
        volume.setBlockIncrement(5);
        HBox.setHgrow(volume, Priority.ALWAYS);
        percent.getStyleClass().add("md-label-large");
        percent.setMinWidth(36);
        percent.setId("music-volume-percent");
        Label volumeLabel = new Label("Volume");
        volumeLabel.getStyleClass().add("md-label-large");
        HBox controls = new HBox(8, previous, play, next, volumeLabel, volume, percent);
        controls.setAlignment(Pos.CENTER_LEFT);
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
        remove.setOnAction(event -> {
            Path selected = playlist.getSelectionModel().getSelectedItem();
            if (selected != null && onRemove != null) onRemove.accept(selected);
        });
        playSelected.disableProperty().bind(playlist.getSelectionModel().selectedItemProperty().isNull().or(playlist.disabledProperty()));
        playSelected.setOnAction(event -> selectTrack());
        playlist.setOnMouseClicked(event -> {
            if (event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2) selectTrack();
        });
        playlist.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER) {
                selectTrack();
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
        root.getChildren().addAll(header, controls, error, playlistBox);
    }

    private static Button button(String text, String id, String... styles) {
        Button button = new MaterialButton(text, styles);
        button.setId(id);
        button.getStyleClass().add("music-button");
        button.setAccessibleText(text);
        button.setMinWidth(Button.USE_PREF_SIZE);
        return button;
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
        play.setText(playing ? "Pause" : "Play");
        play.setAccessibleText(playing ? "Pause music" : "Play music");
        play.setDisable(closed || !hasMusic);
        previous.setDisable(closed || !hasPlaylist);
        next.setDisable(closed || !hasPlaylist);
        add.setDisable(closed);
        volume.setDisable(closed);
        playlistToggle.setDisable(closed);
        playlist.setDisable(closed);
    }

    /** Displays the service volume, expressed from zero to one. */
    public void showVolume(double value) {
        volume.setValue(value * 100);
        percent.setText(Math.round(value * 100) + "%");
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

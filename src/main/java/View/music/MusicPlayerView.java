package View.music;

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
    private final Button play = button("Play", "music-play");
    private final Button next = button("Next", "music-next");
    private final Button add = button("Add MP3", "music-add");
    private final ToggleButton playlistToggle = new ToggleButton("Playlist (0)");
    private final Slider volume = new Slider(0, 100, 50);
    private final Label percent = new Label("50%");
    private final ListView<Path> playlist = new ListView<>();
    private final Button playSelected = button("Play selected", "music-play-selected");
    private final VBox playlistBox = new VBox(6, playlist, playSelected);
    private DoubleConsumer onVolume;
    private Consumer<Path> onSelect;
    private int displayedIndex = -2;

    public MusicPlayerView() {
        root.setId("music-player");
        root.getStyleClass().add("music-player");
        track.setId("music-track");
        track.getStyleClass().add("music-track");
        track.setMinWidth(0);
        track.setMaxWidth(Double.MAX_VALUE);
        status.setId("music-status");
        status.getStyleClass().add("music-status");
        status.setMinWidth(0);
        VBox title = new VBox(2, track, status);
        title.setMinWidth(0);
        HBox.setHgrow(title, Priority.ALWAYS);
        playlistToggle.setId("music-playlist-toggle");
        playlistToggle.getStyleClass().add("music-button");
        HBox header = new HBox(8, title, playlistToggle, add);
        header.setAlignment(Pos.CENTER_LEFT);

        volume.setId("music-volume");
        volume.setAccessibleText("Music volume");
        volume.setMinWidth(60);
        volume.setPrefWidth(120);
        volume.setMaxWidth(180);
        volume.setBlockIncrement(5);
        HBox.setHgrow(volume, Priority.ALWAYS);
        percent.setMinWidth(36);
        percent.setId("music-volume-percent");
        HBox controls = new HBox(8, previous, play, next, new Label("Volume"), volume, percent);
        controls.setAlignment(Pos.CENTER_LEFT);
        volume.valueProperty().addListener((observable, oldValue, value) -> {
            if (onVolume != null) onVolume.accept(value.doubleValue());
        });

        playlist.setId("music-playlist");
        playlist.setAccessibleText("Background music playlist");
        playlist.setPlaceholder(new Label("No songs yet. Choose Add MP3."));
        playlist.setPrefHeight(130);
        playlist.setMinHeight(80);
        playlist.setCellFactory(list -> new ListCell<>() {
            @Override protected void updateItem(Path item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getFileName().toString());
                setTooltip(empty || item == null ? null : new Tooltip(item.toString()));
            }
        });
        playSelected.disableProperty().bind(playlist.getSelectionModel().selectedItemProperty().isNull());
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
        error.getStyleClass().add("music-error");
        error.setMinWidth(0);
        error.setMaxWidth(Double.MAX_VALUE);
        error.setVisible(false);
        error.managedProperty().bind(error.visibleProperty());
        root.getChildren().addAll(header, controls, error, playlistBox);
    }

    private static Button button(String text, String id) {
        Button button = new Button(text);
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

    public Parent getRoot() { return root; }
    public void setTracks(ObservableList<Path> tracks) { playlist.setItems(tracks); }
    public void setOnPrevious(Runnable action) { previous.setOnAction(action == null ? null : e -> action.run()); }
    public void setOnPlayPause(Runnable action) { play.setOnAction(action == null ? null : e -> action.run()); }
    public void setOnNext(Runnable action) { next.setOnAction(action == null ? null : e -> action.run()); }
    public void setOnAdd(Runnable action) { add.setOnAction(action == null ? null : e -> action.run()); }
    public void setOnVolumeChanged(DoubleConsumer action) { onVolume = action; }
    public void setOnTrackSelected(Consumer<Path> action) { onSelect = action; }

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

    public void showVolume(double value) {
        volume.setValue(value * 100);
        percent.setText(Math.round(value * 100) + "%");
    }

    /** Errors stay in the bar, without modal dialogs that could interrupt a game turn. */
    public void showError(String message) {
        error.setText(message);
        error.setAccessibleText(message);
        error.setTooltip(message.isBlank() ? null : new Tooltip(message));
        error.setVisible(!message.isBlank());
    }
}

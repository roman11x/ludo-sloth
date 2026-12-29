package Controller.music;

import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;
import javafx.beans.value.ChangeListener;
import javafx.animation.PauseTransition;
import javafx.util.Duration;

import java.nio.file.Path;
import java.util.function.Consumer;

/** JavaFX-only adapter; opened lazily when the user selects a track. */
final class JavaFxMusicPlayer implements MusicService.Playback {
    private final Media media;
    private final MediaPlayer player;
    private final PauseTransition loadingTimeout = new PauseTransition(Duration.seconds(10));
    private ChangeListener<MediaPlayer.Status> statusListener;
    private Consumer<MusicService.Status> stateChanged = ignored -> { };
    private boolean ended;
    private ChangeListener<Duration> timeListener;
    private java.util.function.BiConsumer<Double, Double> timeChanged = (elapsed, total) -> { };

    JavaFxMusicPlayer(Path file) {
        media = new Media(file.toUri().toString());
        player = new MediaPlayer(media);
    }

    @Override
    public void play() {
        boolean restarting = ended;
        if (ended) {
            player.seek(Duration.ZERO);
            ended = false;
        }
        player.play();
        // At natural EOF JavaFX can remain PLAYING, so replay need not emit a status change.
        if (restarting && player.getStatus() == MediaPlayer.Status.PLAYING) {
            stateChanged.accept(MusicService.Status.PLAYING);
        }
    }

    /** Pauses current audio and cancels any outstanding request to play when ready. */
    @Override
    public void pause() { player.pause(); }

    @Override
    public void setVolume(double volume) { player.setVolume(volume); }

    /** Returns the current audio lifecycle state. */
    @Override
    public MusicService.Status status() {
        if (ended) return MusicService.Status.ENDED;
        // The native player may not have published its first status during asynchronous setup.
        MediaPlayer.Status current = player.getStatus();
        if (current == null) return MusicService.Status.LOADING;
        return switch (current) {
            case UNKNOWN -> MusicService.Status.LOADING;
            case READY, STOPPED -> MusicService.Status.READY;
            case PLAYING, STALLED -> MusicService.Status.PLAYING;
            case PAUSED -> MusicService.Status.PAUSED;
            case HALTED -> MusicService.Status.FAILED;
            case DISPOSED -> MusicService.Status.CLOSED;
        };
    }

    /** Returns the latest nonfatal error details, or an empty string when there are none. */
    @Override
    public String error() {
        var failure = player.getError() != null ? player.getError() : media.getError();
        return failure == null ? null : failure.toString();
    }

    @Override
    public void onStatus(Consumer<MusicService.Status> listener) {
        stateChanged = listener;
        statusListener = (observable, oldValue, newValue) -> {
            MusicService.Status current = status();
            if (current != MusicService.Status.LOADING) loadingTimeout.stop();
            listener.accept(current);
        };
        player.statusProperty().addListener(statusListener);
        player.setOnEndOfMedia(() -> {
            ended = true;
            listener.accept(MusicService.Status.ENDED);
        });
    }

    @Override
    public void onError(Consumer<String> listener) {
        player.setOnError(() -> listener.accept(error()));
        media.setOnError(() -> listener.accept(error()));
        // Some malformed files never publish READY or an error. Do not leave loading open-ended.
        loadingTimeout.setOnFinished(event -> {
            if (status() == MusicService.Status.LOADING) listener.accept("MP3 loading timed out.");
        });
        if (status() == MusicService.Status.LOADING) loadingTimeout.play();
    }

    @Override
    public void onTime(java.util.function.BiConsumer<Double, Double> listener) {
        timeChanged = listener;
        timeListener = (observable, before, now) -> publishTime();
        player.currentTimeProperty().addListener(timeListener);
        player.totalDurationProperty().addListener(timeListener);
        publishTime();
    }

    private void publishTime() {
        timeChanged.accept(seconds(player.getCurrentTime()), seconds(player.getTotalDuration()));
    }

    private static double seconds(Duration value) {
        return value == null || value.isUnknown() || value.isIndefinite() ? 0 : value.toSeconds();
    }

    @Override
    public void seek(double seconds) {
        ended = false;
        player.seek(Duration.seconds(seconds));
    }

    @Override
    public void dispose() {
        loadingTimeout.stop();
        loadingTimeout.setOnFinished(null);
        if (timeListener != null) {
            player.currentTimeProperty().removeListener(timeListener);
            player.totalDurationProperty().removeListener(timeListener);
        }
        timeChanged = (elapsed, total) -> { };
        if (statusListener != null) player.statusProperty().removeListener(statusListener);
        player.setOnEndOfMedia(null);
        player.setOnError(null);
        media.setOnError(null);
        stateChanged = ignored -> { };
        player.dispose();
    }
}

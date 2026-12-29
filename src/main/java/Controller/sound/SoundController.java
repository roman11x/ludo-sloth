package Controller.sound;

import java.io.IOException;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

import Model.sound.SoundSettings;
import View.sound.SoundButton;
import View.sound.SoundEffect;
import View.sound.SoundGroup;
import View.sound.SoundPlayer;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;

/**
 * Plays the sound effects the player wants to hear. Every choice applies at once and is remembered.
 * There is one for as long as the application runs. Use it on the JavaFX thread.
 */
public final class SoundController implements SoundPlayer {

    private static final System.Logger LOG = System.getLogger(SoundController.class.getName());

    private final SoundPlayer player;
    private final Path file;
    private final BooleanProperty on;
    private final Map<SoundGroup, BooleanProperty> groups = new EnumMap<>(SoundGroup.class);

    /**
     * @param file where the choices are kept, normally {@link #settingsPath()}
     */
    public SoundController(SoundPlayer player, Path file) {
        this.player = Objects.requireNonNull(player, "player");
        this.file = Objects.requireNonNull(file, "file");
        SoundSettings settings = SoundSettings.load(file);
        on = choice(!settings.muted());
        for (SoundGroup group : SoundGroup.values()) {
            groups.put(group, choice(!settings.mutedGroups().contains(group.name())));
        }
    }

    private BooleanProperty choice(boolean heard) {
        BooleanProperty choice = new SimpleBooleanProperty(heard);
        choice.addListener(changed -> save());
        return choice;
    }

    /** Returns {@code <user home>/Ludo Sloth/sounds.properties}, next to the game history. */
    public static Path settingsPath() {
        return Path.of(System.getProperty("user.home"), "Ludo Sloth", "sounds.properties");
    }

    /** A loudspeaker button for a screen. All of them show and change the same choices. */
    public SoundButton newButton() {
        return new SoundButton(on, groups);
    }

    @Override
    public void play(SoundEffect effect, int semitones, float gain) {
        if (on.get() && groups.get(effect.group()).get()) {
            player.play(effect, semitones, gain);
        }
    }

    private void save() {
        try {
            new SoundSettings(!on.get(), groups.keySet().stream().filter(group -> !groups.get(group).get())
                    .map(SoundGroup::name).toList()).save(file);
        } catch (IOException notSaved) {
            LOG.log(System.Logger.Level.WARNING, "The sound settings apply only until the game closes", notSaved);
        }
    }
}

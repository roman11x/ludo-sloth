package View.sound;

/** Plays sound effects. Returns at once and never fails, whatever the computer's sound can do. */
@FunctionalInterface
public interface SoundPlayer {

    /** Plays nothing: for tests and developer previews. */
    SoundPlayer SILENT = (effect, semitones, gain) -> { };

    /**
     * @param semitones how much higher to play the sound; negative is lower
     * @param gain      1 for the sound's usual loudness
     */
    void play(SoundEffect effect, int semitones, float gain);

    /** Plays the sound as it was made. */
    default void play(SoundEffect effect) {
        play(effect, 0, 1);
    }
}

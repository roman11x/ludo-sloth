package View.sound;

/** The kinds of sounds a player can turn off one by one. */
public enum SoundGroup {
    DICE("Dice"),
    STEPS("Steps"),
    PIECES("Captures, blocks and wins"),
    QUESTIONS("Questions and surprises");

    private final String text;

    SoundGroup(String text) {
        this.text = text;
    }

    String text() {
        return text;
    }
}

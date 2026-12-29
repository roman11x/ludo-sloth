package View.sound;

/** The game's short sounds. {@link SoundSynth} makes each one, unless there is a recording of it. */
public enum SoundEffect {
    DICE_ROLL(SoundGroup.DICE, 0.45f),
    SIX(SoundGroup.DICE, 0.5f),
    DOUBLE_SIX(SoundGroup.DICE, 0.8f),
    THIRD_SIX(SoundGroup.DICE, 0.45f),
    NO_MOVE(SoundGroup.DICE, 0.22f),
    STEP_RED(SoundGroup.STEPS, 0.6f),
    STEP_GREEN(SoundGroup.STEPS, 0.32f),
    STEP_YELLOW(SoundGroup.STEPS, 0.24f),
    STEP_BLUE(SoundGroup.STEPS, 0.26f),
    LEAVE_CASTLE(SoundGroup.PIECES, 0.5f),
    SENT_TO_CASTLE(SoundGroup.PIECES, 0.7f),
    DOUBLE_BLOCK(SoundGroup.PIECES, 0.6f),
    PIECE_HOME(SoundGroup.PIECES, 0.65f),
    QUESTION(SoundGroup.QUESTIONS, 0.35f),
    RIGHT_ANSWER(SoundGroup.QUESTIONS, 0.55f),
    WRONG_ANSWER(SoundGroup.QUESTIONS, 0.45f),
    GOOD_SURPRISE(SoundGroup.QUESTIONS, 0.55f),
    BAD_SURPRISE(SoundGroup.QUESTIONS, 0.5f),
    WIN(SoundGroup.PIECES, 0.9f);

    private final SoundGroup group;
    private final float loudness;

    SoundEffect(SoundGroup group, float loudness) {
        this.group = group;
        this.loudness = loudness;
    }

    public SoundGroup group() {
        return group;
    }

    /** How loud the sound is beside the others, from 0 to 1. */
    float loudness() {
        return loudness;
    }
}

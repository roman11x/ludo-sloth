package View.sound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class SoundSynthTest {

    @ParameterizedTest
    @EnumSource(SoundEffect.class)
    void everySoundIsShortFullAndStartsAndEndsInSilence(SoundEffect effect) {
        float[] samples = SoundSynth.make(effect);
        float peak = 0;
        for (float sample : samples) {
            peak = Math.max(peak, Math.abs(sample));
        }
        assertEquals(1, peak, 0.001);
        assertTrue(samples.length <= 1.5 * SoundSynth.RATE, "too long");
        // Anything else is heard as a click
        assertEquals(0, samples[0], 0.02);
        assertEquals(0, samples[samples.length - 1], 0.02);
    }

    @ParameterizedTest
    @EnumSource(value = SoundEffect.class, names = "STEP_.*", mode = EnumSource.Mode.MATCH_ALL)
    void aStepIsOverBeforeTheNextSquare(SoundEffect step) {
        assertTrue(SoundSynth.make(step).length < 0.2 * SoundSynth.RATE);
    }
}

package View.sound;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class VoiceTest {

    private static final float[] RAMP = {0, 0.1f, 0.2f, 0.3f};

    @Test
    void continuesWhereItStoppedAndAddsToWhatIsThere() {
        Voice voice = new Voice(RAMP, 0, 1);
        voice.addTo(new float[2]);
        assertFalse(voice.isOver());
        float[] mix = {0.5f, 0.5f, 0.5f};
        voice.addTo(mix);
        assertArrayEquals(new float[]{0.7f, 0.8f, 0.5f}, mix, 0.0001f);
        assertTrue(voice.isOver());
    }

    @Test
    void anOctaveHigherIsTwiceAsFast() {
        float[] mix = new float[4];
        new Voice(RAMP, 12, 1).addTo(mix);
        assertArrayEquals(new float[]{0, 0.2f, 0, 0}, mix, 0.0001f);
    }

    @Test
    void findsValuesBetweenSamplesAndEndsInSilence() {
        assertEquals(0.15f, Voice.between(RAMP, 1.5), 0.0001f);
        assertEquals(0.15f, Voice.between(RAMP, 3.5), 0.0001f);
    }
}

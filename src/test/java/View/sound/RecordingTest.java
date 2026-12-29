package View.sound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.UnsupportedAudioFileException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RecordingTest {

    @ParameterizedTest
    @CsvSource({"44100, 1", "44100, 2", "48000, 2", "22050, 1"})
    void keepsTheLengthAndShapeOfTheRecording(int rate, int channels) throws Exception {
        float[] samples = Recording.read(new ByteArrayInputStream(wav(rate, channels)));
        assertEquals(SoundSynth.RATE, samples.length, 2);
        // Halfway up the rising left channel; the right one is silent
        assertEquals(0.5 / channels, samples[samples.length / 2], 0.01);
        assertEquals(0.25 / channels, samples[samples.length / 4], 0.01);
    }

    @Test
    void refusesOtherFiles() {
        assertThrows(UnsupportedAudioFileException.class,
                () -> Recording.read(new ByteArrayInputStream("not a sound".getBytes())));
    }

    /** One second that rises from silence to full loudness on the first channel only. */
    private static byte[] wav(int rate, int channels) throws IOException {
        byte[] data = new byte[rate * channels * 2];
        for (int i = 0; i < rate; i++) {
            int value = (int) ((long) i * Short.MAX_VALUE / rate);
            data[i * channels * 2] = (byte) value;
            data[i * channels * 2 + 1] = (byte) (value >> 8);
        }
        ByteArrayOutputStream file = new ByteArrayOutputStream();
        AudioSystem.write(new AudioInputStream(new ByteArrayInputStream(data),
                new AudioFormat(rate, 16, channels, true, false), rate), AudioFileFormat.Type.WAVE, file);
        return file.toByteArray();
    }
}

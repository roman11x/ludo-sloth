package View.sound;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Optional;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.UnsupportedAudioFileException;

/**
 * A recorded sound that takes the place of the one made in code: {@code /sounds/} and the effect's
 * name in lower case, such as {@code /sounds/dice_roll.wav}, mono or stereo.
 */
final class Recording {

    private static final System.Logger LOG = System.getLogger(Recording.class.getName());

    private Recording() {
    }

    /** The recording of {@code effect}, or nothing if there is none or it cannot be read. */
    static Optional<float[]> of(SoundEffect effect) {
        String name = "/sounds/" + effect.name().toLowerCase(Locale.ROOT) + ".wav";
        try (InputStream file = Recording.class.getResourceAsStream(name)) {
            return file == null ? Optional.empty() : Optional.of(read(file));
        } catch (IOException | UnsupportedAudioFileException | IllegalArgumentException unreadable) {
            LOG.log(System.Logger.Level.WARNING, name + " cannot be used; playing the made sound", unreadable);
            return Optional.empty();
        }
    }

    /** Reads a WAV file as mono samples at {@link SoundSynth#RATE}. */
    static float[] read(InputStream file) throws IOException, UnsupportedAudioFileException {
        try (AudioInputStream original = AudioSystem.getAudioInputStream(new BufferedInputStream(file))) {
            AudioFormat format = original.getFormat();
            int channels = format.getChannels();
            AudioFormat plain = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, format.getSampleRate(), 16,
                    channels, 2 * channels, format.getSampleRate(), false);
            try (AudioInputStream decoded = AudioSystem.getAudioInputStream(plain, original)) {
                return resample(mono(decoded.readAllBytes(), channels), format.getSampleRate() / SoundSynth.RATE);
            }
        }
    }

    private static float[] mono(byte[] bytes, int channels) {
        float[] samples = new float[bytes.length / (2 * channels)];
        for (int i = 0; i < samples.length; i++) {
            float sum = 0;
            for (int channel = 0; channel < channels; channel++) {
                int at = 2 * (i * channels + channel);
                sum += (short) ((bytes[at] & 0xff) | bytes[at + 1] << 8);
            }
            samples[i] = sum / channels / 32768;
        }
        return samples;
    }

    private static float[] resample(float[] samples, double step) {
        float[] result = new float[(int) (samples.length / step)];
        for (int i = 0; i < result.length; i++) {
            result[i] = Voice.between(samples, i * step);
        }
        return result;
    }
}

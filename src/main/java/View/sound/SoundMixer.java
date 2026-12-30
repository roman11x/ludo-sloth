package View.sound;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Supplier;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;

/**
 * Plays the sound effects through one audio line, on a daemon thread, so that a slow sound device
 * never holds up the game or keeps it running. Without a usable device the game is simply silent.
 */
public final class SoundMixer implements SoundPlayer {

    private static final AudioFormat FORMAT = new AudioFormat(SoundSynth.RATE, 16, 2, true, false);
    private static final int BYTES_PER_FRAME = 4;
    private static final int BLOCK_FRAMES = 256;
    // About 45 ms: short enough to feel immediate
    private static final int BUFFER_FRAMES = 2048;
    private static final int MAX_VOICES = 8;

    /** Guarded by itself. */
    private final Deque<Voice> voices = new ArrayDeque<>();
    /** Empty until the sounds can be played. */
    private volatile Map<SoundEffect, float[]> sounds = Map.of();

    /** Uses the computer's sound device. */
    public SoundMixer() {
        this(SoundMixer::openLine);
    }

    /** @param device opens the audio line, or gives {@code null} if there is none */
    SoundMixer(Supplier<SourceDataLine> device) {
        Thread thread = new Thread(() -> run(device), "sound effects");
        thread.setDaemon(true);
        thread.start();
    }

    private static SourceDataLine openLine() {
        try {
            SourceDataLine line = AudioSystem.getSourceDataLine(FORMAT);
            line.open(FORMAT, BUFFER_FRAMES * BYTES_PER_FRAME);
            return line;
        } catch (LineUnavailableException | IllegalArgumentException | SecurityException noSound) {
            return null;
        }
    }

    @Override
    public void play(SoundEffect effect, int semitones, float gain) {
        float[] samples = sounds.get(effect);
        if (samples == null) {
            return;
        }
        synchronized (voices) {
            if (voices.size() == MAX_VOICES) {
                voices.removeFirst();
            }
            voices.add(new Voice(samples, semitones, gain * effect.loudness()));
            voices.notifyAll();
        }
    }

    private void run(Supplier<SourceDataLine> device) {
        Map<SoundEffect, float[]> made = new EnumMap<>(SoundEffect.class);
        for (SoundEffect effect : SoundEffect.values()) {
            made.put(effect, Recording.of(effect).orElseGet(() -> SoundSynth.make(effect)));
        }
        SourceDataLine line = device.get();
        if (line == null) {
            return;
        }
        sounds = made;
        float[] mix = new float[BLOCK_FRAMES];
        byte[] bytes = new byte[BLOCK_FRAMES * BYTES_PER_FRAME];
        try (line) {
            while (true) {
                waitForSound();
                line.start();
                while (mixNext(mix)) {
                    toBytes(mix, bytes);
                    line.write(bytes, 0, bytes.length);
                }
                // Rests between sounds, because an audio line in use keeps the computer awake
                line.drain();
                line.stop();
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        }
    }

    private void waitForSound() throws InterruptedException {
        synchronized (voices) {
            while (voices.isEmpty()) {
                voices.wait();
            }
        }
    }

    /** Fills {@code mix} with the next moment of all the sounds; false if none is playing. */
    private boolean mixNext(float[] mix) {
        synchronized (voices) {
            Arrays.fill(mix, 0);
            voices.forEach(voice -> voice.addTo(mix));
            boolean playing = !voices.isEmpty();
            voices.removeIf(Voice::isOver);
            return playing;
        }
    }

    /** Writes the mix as 16-bit stereo. Loud moments are rounded off instead of cut, which would crackle. */
    static void toBytes(float[] mix, byte[] bytes) {
        int at = 0;
        for (float sample : mix) {
            int value = (int) (Math.tanh(sample) * Short.MAX_VALUE);
            for (int channel = 0; channel < 2; channel++) {
                bytes[at++] = (byte) value;
                bytes[at++] = (byte) (value >> 8);
            }
        }
    }
}

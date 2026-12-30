package View.sound;

import java.util.Random;

/**
 * Makes the sound effects in code, so the game needs no sound files. The tones are soft, because
 * some of these sounds are heard hundreds of times in a game.
 */
final class SoundSynth {

    static final int RATE = 44_100;

    // Notes in Hz
    private static final double D3 = 146.8;
    private static final double G3 = 196;
    private static final double C4 = 261.6;
    private static final double D4 = 293.7;
    private static final double E4 = 329.6;
    private static final double G4 = 392;
    private static final double A4 = 440;
    private static final double C5 = 523.3;
    private static final double E5 = 659.3;
    private static final double G5 = 784;
    private static final double C6 = 1046.5;

    // How strong each overtone is, starting with the note itself
    private static final double[] SOFT = {1, 0.12};
    private static final double[] MARIMBA = {1, 0, 0, 0.35};
    private static final double[] MUSIC_BOX = {1, 0.05, 0.3, 0, 0.12};
    private static final double[] MUTED = {1, 0, 0.11, 0, 0.04};
    private static final double[] BELL = {1, 0.4, 0.2, 0.1};

    private final Random random = new Random(7);
    private final float[] samples;

    private SoundSynth(int milliseconds) {
        samples = new float[RATE * milliseconds / 1000];
    }

    /** The sound as samples from -1 to 1, {@value #RATE} a second. */
    static float[] make(SoundEffect effect) {
        return switch (effect) {
            case DICE_ROLL -> dice();
            case SIX -> new SoundSynth(240).note(0, G4, MARIMBA, 90, 1).note(80, C5, MARIMBA, 110, 1).done();
            // Two quick knocks, a run, and a third knock that comes late: the sloth needs its time
            case DOUBLE_SIX -> new SoundSynth(900).note(0, G4, MARIMBA, 90, 1).note(90, G4, MARIMBA, 90, 1)
                    .note(200, C5, BELL, 160, 0.8).note(280, E5, BELL, 160, 0.8).note(360, G5, BELL, 160, 0.8)
                    .note(440, C6, BELL, 200, 0.9).note(720, G3, MARIMBA, 90, 0.8).done();
            // A disappointed sigh
            case THIRD_SIX -> new SoundSynth(620).glide(0, G4, C4 / 2, 600, MUTED, 7, 0.9).breath(40, 480, 0.12).done();
            case NO_MOVE -> new SoundSynth(200).glide(0, 240, 185, 190, SOFT, 0, 1).done();
            case STEP_RED -> new SoundSynth(170).pluck(C4).done();
            case STEP_GREEN -> new SoundSynth(130).note(0, C4, MARIMBA, 70, 1).done();
            case STEP_YELLOW -> new SoundSynth(170).note(0, C5, MUSIC_BOX, 90, 1).done();
            case STEP_BLUE -> new SoundSynth(130).glide(0, C4 * 0.97, C4, 120, SOFT, 0, 1).done();
            // A tiny yawn, then a springy pop
            case LEAVE_CASTLE -> new SoundSynth(430).glide(0, 230, 330, 200, MUTED, 6, 0.55).breath(0, 200, 0.06)
                    .glide(220, 220, 620, 170, SOFT, 0, 1).done();
            case SENT_TO_CASTLE -> new SoundSynth(330).breath(0, 60, 0.9).glide(0, 700, 150, 320, MUTED, 0, 1).done();
            case DOUBLE_BLOCK -> new SoundSynth(260).note(0, G3, MARIMBA, 90, 1).note(75, D4, MARIMBA, 110, 1).done();
            case PIECE_HOME -> new SoundSynth(560).note(0, C5, BELL, 160, 1).note(90, E5, BELL, 160, 1)
                    .note(180, G5, BELL, 260, 1).done();
            case QUESTION -> new SoundSynth(260).note(0, D4, SOFT, 90, 1).note(110, A4, SOFT, 110, 1).done();
            case RIGHT_ANSWER -> new SoundSynth(330).note(0, E5, BELL, 110, 1).note(90, G5, BELL, 170, 1).done();
            case WRONG_ANSWER -> new SoundSynth(380).note(0, E4, MUTED, 120, 1).note(130, C4, MUTED, 170, 1).done();
            case GOOD_SURPRISE -> new SoundSynth(380).glide(0, C4, 880, 260, SOFT, 0, 0.8).note(230, C6, MUSIC_BOX, 110, 0.7).done();
            case BAD_SURPRISE -> new SoundSynth(420).glide(0, A4, D3, 400, MARIMBA, 5, 1).done();
            case WIN -> new SoundSynth(1500).note(0, C4, MARIMBA, 200, 1).note(130, G4, MARIMBA, 200, 1)
                    .note(260, E5, BELL, 220, 0.9).note(390, G5, BELL, 240, 0.9).note(560, C5, BELL, 450, 0.7)
                    .note(560, E5, BELL, 450, 0.7).note(560, C6, BELL, 500, 0.9).done();
        };
    }

    private static float[] dice() {
        SoundSynth sound = new SoundSynth(560);
        // The knocks come further apart as the die slows down
        int[] times = {0, 55, 105, 175, 255, 350, 470};
        for (int time : times) {
            double pitch = 520 + sound.random.nextInt(380);
            sound.breath(time, 14, 0.5).note(time, pitch, MARIMBA, 22, 0.9 - time / 1000.0);
        }
        return sound.done();
    }

    /** A struck note that fades by itself. */
    private SoundSynth note(int startMs, double pitch, double[] overtones, double fadeMs, double gain) {
        return tone(startMs, pitch, pitch, samples.length * 1000.0 / RATE - startMs, overtones, 0, gain, fadeMs);
    }

    /** A tone that slides from one pitch to another, with {@code wobble} waves a second. */
    private SoundSynth glide(int startMs, double from, double to, double lengthMs, double[] overtones,
                             double wobble, double gain) {
        return tone(startMs, from, to, lengthMs, overtones, wobble, gain, lengthMs * 0.6);
    }

    private SoundSynth tone(int startMs, double from, double to, double lengthMs, double[] overtones,
                            double wobble, double gain, double fadeMs) {
        int start = startMs * RATE / 1000;
        int length = Math.min((int) (lengthMs * RATE / 1000), samples.length - start);
        double phase = 0;
        for (int i = 0; i < length; i++) {
            double part = (double) i / length;
            double pitch = from * Math.pow(to / from, part);
            if (wobble > 0) {
                pitch *= 1 + 0.025 * Math.sin(2 * Math.PI * wobble * i / RATE);
            }
            phase += 2 * Math.PI * pitch / RATE;
            double wave = 0;
            for (int n = 0; n < overtones.length; n++) {
                wave += overtones[n] * Math.sin(phase * (n + 1));
            }
            samples[start + i] += (float) (gain * wave * fade(i, length, fadeMs));
        }
        return this;
    }

    /** Soft noise, for knocks and sighs. */
    private SoundSynth breath(int startMs, int lengthMs, double gain) {
        int start = startMs * RATE / 1000;
        int length = Math.min(lengthMs * RATE / 1000, samples.length - start);
        double smooth = 0;
        for (int i = 0; i < length; i++) {
            smooth += 0.25 * (random.nextDouble() * 2 - 1 - smooth);
            samples[start + i] += (float) (gain * smooth * Math.sin(Math.PI * i / length));
        }
        return this;
    }

    /** A plucked string (Karplus-Strong): noise that goes round a short loop and softens each time. */
    private SoundSynth pluck(double pitch) {
        double[] string = new double[(int) Math.round(RATE / pitch)];
        for (int i = 0; i < string.length; i++) {
            string[i] = random.nextDouble() * 2 - 1;
        }
        for (int i = 0; i < samples.length; i++) {
            int at = i % string.length;
            samples[i] += (float) (string[at] * fade(i, samples.length, 90));
            string[at] = 0.498 * (string[at] + string[(at + 1) % string.length]);
        }
        return this;
    }

    /** A quick start, an even fade, and silence at the very end, so that nothing clicks. */
    private static double fade(int i, int length, double fadeMs) {
        double ms = i * 1000.0 / RATE;
        double left = (length - i) * 1000.0 / RATE;
        return Math.min(1, ms / 3) * Math.exp(-ms / fadeMs) * Math.min(1, left / 8);
    }

    /** The samples, made as loud as they can be without distortion. */
    private float[] done() {
        float peak = 0;
        for (float sample : samples) {
            peak = Math.max(peak, Math.abs(sample));
        }
        for (int i = 0; i < samples.length; i++) {
            samples[i] /= peak;
        }
        return samples;
    }
}

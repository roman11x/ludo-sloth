package View.sound;

/** One sound that is playing: its samples, how fast they go by, and how far they have come. */
final class Voice {

    private final float[] samples;
    private final double step;
    private final float gain;
    private double position;

    Voice(float[] samples, int semitones, float gain) {
        this.samples = samples;
        // An octave, 12 semitones, is twice the speed
        this.step = Math.pow(2, semitones / 12.0);
        this.gain = gain;
    }

    /** Adds the next part of this sound to {@code mix}. */
    void addTo(float[] mix) {
        for (int i = 0; i < mix.length && !isOver(); i++) {
            mix[i] += gain * between(samples, position);
            position += step;
        }
    }

    boolean isOver() {
        return position >= samples.length;
    }

    /** The value at a position between two samples. */
    static float between(float[] samples, double position) {
        int before = (int) position;
        float next = before + 1 < samples.length ? samples[before + 1] : 0;
        return (float) (samples[before] + (next - samples[before]) * (position - before));
    }
}

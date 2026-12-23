package os.karbyn.calls.core;

/** Fills gaps with the end of the last audible frame, faded out, instead of a click. */
final class Concealer {
    private static final float FADE_PER_FRAME = 0.55f;

    private final short[] last;
    private float level;

    Concealer(int frameSamples) {
        last = new short[frameSamples];
    }

    /** Smooths the start of the first good frame after a gap. */
    void good(short[] pcm) {
        if (level < 1) {
            int ramp = pcm.length / 4;
            for (int i = 0; i < ramp; i++) {
                pcm[i] = (short) (pcm[i] * i / ramp);
            }
        }
        System.arraycopy(pcm, 0, last, 0, last.length);
        level = 1;
    }

    void fill(short[] pcm) {
        float start = level;
        float end = level * FADE_PER_FRAME < 0.05f ? 0 : level * FADE_PER_FRAME;
        for (int i = 0; i < pcm.length; i++) {
            // Played backwards, so that the waveform continues without a step.
            pcm[i] = (short) (last[last.length - 1 - i] * (start + (end - start) * i / pcm.length));
        }
        for (int i = 0, k = last.length - 1; i < k; i++, k--) {
            short swap = last[i];
            last[i] = last[k];
            last[k] = swap;
        }
        level = end;
    }
}

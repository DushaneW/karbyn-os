package os.karbyn.calls.core;

import java.security.SecureRandom;

/**
 * Changes the voice before it is encrypted. It fools the ear; it does not make the speaker
 * anonymous to somebody who analyses a recording.
 *
 * <p>The signal is read from a delay line at another speed. When the reader gets too close to or
 * too far from the writer it jumps by a whole number of voice periods, found by correlation.
 */
public final class VoiceChanger {
    public enum Mode { OFF, LOW, HIGH, ROBOT }

    private static final int SIZE = 1 << 14;
    private static final int MASK = SIZE - 1;

    private final int sampleRate;
    private final int fade;
    private final int compared;
    private final int minJump;
    private final int maxJump;
    private final int minDelay;
    private final int maxDelay;
    private final float[] line = new float[SIZE];
    private final SecureRandom random = new SecureRandom();
    private Mode mode = Mode.OFF;
    private double speed = 1;
    private double carrierStep;
    private double carrier;
    private long written;
    private double reader;
    private double oldReader;
    private int fading;

    public VoiceChanger(int sampleRate) {
        this.sampleRate = sampleRate;
        fade = sampleRate / 200;
        compared = sampleRate / 125;
        minJump = sampleRate / 100;
        maxJump = sampleRate / 40;
        minDelay = compared + fade * 2;
        maxDelay = minDelay + maxJump + sampleRate / 100;
        reader = -minDelay;
    }

    /** Picks slightly different settings every time, so that a recording is harder to undo. */
    public synchronized void setMode(Mode mode) {
        this.mode = mode;
        switch (mode) {
            case LOW:
                speed = 0.70 + 0.08 * random.nextDouble();
                break;
            case HIGH:
                speed = 1.40 + 0.15 * random.nextDouble();
                break;
            case ROBOT:
                speed = 0.86 + 0.06 * random.nextDouble();
                carrierStep = 2 * Math.PI * (55 + 20 * random.nextDouble()) / sampleRate;
                break;
            default:
                speed = 1;
                break;
        }
    }

    public synchronized Mode mode() {
        return mode;
    }

    double speed() {
        return speed;
    }

    public synchronized void process(short[] pcm) {
        for (int i = 0; i < pcm.length; i++) {
            line[(int) written & MASK] = pcm[i];
            written++;
            if (mode == Mode.OFF) {
                reader = written - 1 - minDelay;
                fading = 0;
                continue;
            }
            float sample = read(reader);
            if (fading > 0) {
                float old = (float) fading / fade;
                sample = sample * (1 - old) + read(oldReader) * old;
                oldReader += speed;
                fading--;
            }
            reader += speed;
            double delay = written - reader;
            if (fading == 0 && (delay < minDelay || delay > maxDelay)) {
                jump(delay < minDelay ? -1 : 1);
            }
            if (mode == Mode.ROBOT) {
                carrier += carrierStep;
                sample *= (float) (0.35 + 0.9 * Math.abs(Math.sin(carrier)));
            }
            pcm[i] = (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, sample));
        }
        if (carrier > 1000 * Math.PI) {
            carrier -= 1000 * Math.PI;
        }
    }

    private void jump(int direction) {
        long from = (long) reader;
        int best = minJump;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (int distance = minJump; distance <= maxJump; distance += 2) {
            double product = 0;
            double energy = 1;
            for (int i = 0; i < compared; i += 4) {
                float there = line[(int) (from + (long) direction * distance + i) & MASK];
                product += line[(int) (from + i) & MASK] * there;
                energy += there * there;
            }
            double score = product / Math.sqrt(energy);
            if (score > bestScore) {
                bestScore = score;
                best = distance;
            }
        }
        oldReader = reader;
        reader += direction * best;
        fading = fade;
    }

    private float read(double position) {
        long index = (long) Math.floor(position);
        float part = (float) (position - index);
        return line[(int) index & MASK] * (1 - part) + line[(int) (index + 1) & MASK] * part;
    }
}

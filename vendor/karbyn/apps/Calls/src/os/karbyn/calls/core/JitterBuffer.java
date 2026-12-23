package os.karbyn.calls.core;

import java.util.TreeMap;

/**
 * Puts the packets of one stream back in order and hides uneven delays. The delay grows as soon as
 * packets come too late and shrinks slowly when the network is calm.
 */
final class JitterBuffer {
    enum Result { FRAME, LOST, WAITING }

    private static final int MIN_DELAY = 2;
    private static final int MAX_DELAY = 20;
    /** Frames without a late packet before the delay is reduced by one frame. */
    private static final int CALM_FRAMES = 250;
    private static final int MAX_LOST_IN_A_ROW = 15;

    private final TreeMap<Long, byte[]> frames = new TreeMap<>();
    private long next = -1;
    private boolean playing;
    private int delay = MIN_DELAY + 1;
    private int calm;
    private int lost;
    private int lowest = Integer.MAX_VALUE;
    private byte[] frame;

    synchronized void put(long counter, byte[] data) {
        if (playing && counter < next) {
            delay = Math.min(MAX_DELAY, delay + 1);
            calm = 0;
            return;
        }
        frames.put(counter, data);
        while (frames.size() > 2 * MAX_DELAY) {
            frames.pollFirstEntry();
        }
    }

    /** Called once per frame duration. After FRAME, frame() returns the data. */
    synchronized Result next() {
        if (!playing) {
            if (frames.isEmpty() || frames.lastKey() - frames.firstKey() + 1 < delay) {
                return Result.WAITING;
            }
            playing = true;
            next = Math.max(next, frames.firstKey());
            lost = 0;
        }
        frames.headMap(next).clear();
        reduceDelay();
        frame = frames.remove(next);
        if (frame != null) {
            next++;
            lost = 0;
            return Result.FRAME;
        }
        if (frames.isEmpty()) {
            // Nothing newer has arrived, so the packets are late rather than lost: wait for them.
            playing = false;
            delay = Math.min(MAX_DELAY, delay + 1);
            calm = 0;
            return Result.LOST;
        }
        next++;
        if (++lost > MAX_LOST_IN_A_ROW) {
            next = frames.firstKey();
        }
        return Result.LOST;
    }

    synchronized byte[] frame() {
        return frame;
    }

    synchronized int delay() {
        return delay;
    }

    /** Skips one frame when more were in stock than needed for the whole calm period. */
    private void reduceDelay() {
        lowest = Math.min(lowest, frames.size());
        if (++calm < CALM_FRAMES) {
            return;
        }
        if (delay > MIN_DELAY) {
            delay--;
        }
        if (lowest > delay) {
            frames.remove(next);
            next++;
        }
        calm = 0;
        lowest = Integer.MAX_VALUE;
    }
}

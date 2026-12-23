package os.karbyn.common;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.function.Predicate;

/** Makes guessing the app password on the phone slow. Survives restarts of the app. */
public final class Attempts {
    /** Results of check(). */
    public static final long RIGHT = 0;
    public static final long WRONG = -1;

    private static final String KEY = "attempts";
    private static final int FREE = 5;
    private static final long FIRST_WAIT = 30_000;
    private static final long LONGEST_WAIT = 3_600_000;

    private Attempts() {}

    /**
     * Tries a password unless it is too early, and overwrites it.
     *
     * @param now milliseconds since the phone was started: the time of day can be changed by anyone
     * @return RIGHT, WRONG, or the milliseconds until the next attempt is allowed
     */
    public static long check(KeyValueStore values, char[] password, long now,
            Predicate<char[]> opens) {
        long wait = remaining(values, now);
        boolean right = wait == 0 && opens.test(password);
        Arrays.fill(password, '\0');
        if (wait > 0) {
            return wait;
        }
        if (right) {
            succeeded(values);
            return RIGHT;
        }
        failed(values, now);
        wait = remaining(values, now);
        return wait > 0 ? wait : WRONG;
    }

    /** Milliseconds until the next attempt is allowed. */
    public static long remaining(KeyValueStore values, long now) {
        byte[] saved = values.get(KEY);
        if (saved == null) {
            return 0;
        }
        ByteBuffer in = ByteBuffer.wrap(saved);
        int count = in.getInt();
        long since = in.getLong();
        if (now < since) {
            // The phone was restarted, so its clock runs from zero. The wait starts again.
            save(values, count, now);
            since = now;
        }
        return Math.max(0, wait(count) - (now - since));
    }

    public static void failed(KeyValueStore values, long now) {
        byte[] saved = values.get(KEY);
        int count = saved == null ? 0 : ByteBuffer.wrap(saved).getInt();
        save(values, Math.min(count + 1, 1000), now);
    }

    private static void save(KeyValueStore values, int count, long now) {
        values.put(KEY, ByteBuffer.allocate(12).putInt(count).putLong(now).array());
    }

    public static void succeeded(KeyValueStore values) {
        values.delete(KEY);
    }

    private static long wait(int count) {
        return count < FREE ? 0 : Math.min(LONGEST_WAIT, FIRST_WAIT << Math.min(20, count - FREE));
    }
}

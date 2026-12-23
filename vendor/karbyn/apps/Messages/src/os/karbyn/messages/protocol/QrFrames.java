package os.karbyn.messages.protocol;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Splits a pairing payload into several QR codes, because one code with 1.8 kB is too dense for
 * many cameras. The codes are shown in a loop and can be scanned in any order.
 */
public final class QrFrames {
    private static final String PREFIX = "KARBYN:";
    private static final int ID_BYTES = 4;
    private static final int HEADER_BYTES = ID_BYTES + 2;
    private static final int MAX_DATA_BYTES = 300;
    private static final int MAX_FRAMES = 16;
    /** RFC 9285, which matches the compact alphanumeric mode of QR codes. */
    private static final String BASE45 = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ $%*+-./:";

    private QrFrames() {}

    public static List<String> split(byte[] payload) {
        int count = (payload.length + MAX_DATA_BYTES - 1) / MAX_DATA_BYTES;
        if (count < 1 || count > MAX_FRAMES) {
            throw new IllegalArgumentException("payload of " + payload.length + " bytes");
        }
        byte[] id = id(payload);
        List<String> frames = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            // Even parts, so that all codes look the same size to the camera.
            int start = payload.length * i / count;
            int size = payload.length * (i + 1) / count - start;
            byte[] frame = ByteBuffer.allocate(HEADER_BYTES + size)
                    .put(id).put((byte) i).put((byte) count)
                    .put(payload, start, size).array();
            frames.add(PREFIX + encode45(frame));
        }
        return frames;
    }

    /** Collects scanned codes until one payload is complete. */
    public static final class Collector {
        private byte[] id;
        private byte[][] parts;
        private int received;

        /** Returns the payload once every code was seen, null before that. */
        public byte[] add(String text) {
            byte[] frame = text.startsWith(PREFIX) ? decode45(text.substring(PREFIX.length())) : null;
            if (frame == null || frame.length <= HEADER_BYTES) {
                return null;
            }
            int index = frame[ID_BYTES] & 0xff;
            int count = frame[ID_BYTES + 1] & 0xff;
            if (index >= count || count > MAX_FRAMES) {
                return null;
            }
            byte[] frameId = Arrays.copyOf(frame, ID_BYTES);
            if (!Arrays.equals(id, frameId) || parts.length != count) {
                id = frameId;
                parts = new byte[count][];
                received = 0;
            }
            if (parts[index] == null) {
                parts[index] = Arrays.copyOfRange(frame, HEADER_BYTES, frame.length);
                received++;
            }
            if (received < count) {
                return null;
            }
            ByteArrayOutputStream payload = new ByteArrayOutputStream();
            for (byte[] part : parts) {
                payload.write(part, 0, part.length);
            }
            byte[] result = payload.toByteArray();
            byte[] expected = id;
            id = null;
            return Arrays.equals(expected, id(result)) ? result : null;
        }

        public int received() {
            return id == null ? 0 : received;
        }

        public int total() {
            return id == null ? 0 : parts.length;
        }
    }

    private static byte[] id(byte[] payload) {
        try {
            return Arrays.copyOf(MessageDigest.getInstance("SHA-256").digest(payload), ID_BYTES);
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }

    private static String encode45(byte[] data) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < data.length; i += 2) {
            boolean pair = i + 1 < data.length;
            int value = pair ? (data[i] & 0xff) << 8 | (data[i + 1] & 0xff) : data[i] & 0xff;
            text.append(BASE45.charAt(value % 45)).append(BASE45.charAt(value / 45 % 45));
            if (pair) {
                text.append(BASE45.charAt(value / 2025));
            }
        }
        return text.toString();
    }

    private static byte[] decode45(String text) {
        if (text.length() % 3 == 1) {
            return null;
        }
        byte[] data = new byte[text.length() / 3 * 2 + text.length() % 3 / 2];
        for (int in = 0, out = 0; in < text.length(); in += 3) {
            int size = Math.min(3, text.length() - in);
            int value = 0;
            for (int k = size - 1; k >= 0; k--) {
                int digit = BASE45.indexOf(text.charAt(in + k));
                if (digit < 0) {
                    return null;
                }
                value = value * 45 + digit;
            }
            if (value > (size == 3 ? 0xffff : 0xff)) {
                return null;
            }
            if (size == 3) {
                data[out++] = (byte) (value >>> 8);
            }
            data[out++] = (byte) value;
        }
        return data;
    }
}

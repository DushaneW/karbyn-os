package os.karbyn.messages.protocol;

import java.util.Arrays;

/**
 * Carries ciphertext as SMS text. Base85 over the printable ASCII characters that take one septet
 * in the GSM alphabet, so 126 bytes fit in one SMS and 243 in two.
 */
final class SmsText {
    private static final String PREFIX = "%1";
    private static final String ALPHABET = "!\"#$%&'()*+,-./0123456789:;<=>?@"
            + "ABCDEFGHIJKLMNOPQRSTUVWXYZ_abcdefghijklmnopqrstuvwxyz";
    private static final int SINGLE_SMS = 160;
    private static final int SMS_PART = 153;
    private static final int[] VALUES = new int[128];

    static {
        Arrays.fill(VALUES, -1);
        for (int i = 0; i < ALPHABET.length(); i++) {
            VALUES[ALPHABET.charAt(i)] = i;
        }
    }

    private SmsText() {}

    static boolean matches(String text) {
        return text.startsWith(PREFIX);
    }

    /** Number of SMS that data of this size takes. */
    static int smsCount(int bytes) {
        int length = PREFIX.length() + bytes / 4 * 5 + (bytes % 4 == 0 ? 0 : bytes % 4 + 1);
        return length <= SINGLE_SMS ? 1 : (length + SMS_PART - 1) / SMS_PART;
    }

    static String encode(byte[] data) {
        StringBuilder text = new StringBuilder(PREFIX);
        for (int i = 0; i < data.length; i += 4) {
            int size = Math.min(4, data.length - i);
            long group = 0;
            for (int k = 0; k < 4; k++) {
                group = group << 8 | (k < size ? data[i + k] & 0xff : 0);
            }
            char[] chars = new char[5];
            for (int k = 4; k >= 0; k--) {
                chars[k] = ALPHABET.charAt((int) (group % 85));
                group /= 85;
            }
            text.append(chars, 0, size + 1);
        }
        return text.toString();
    }

    /** Returns null for text that encode() cannot have produced. */
    static byte[] decode(String text) {
        int length = text.length() - PREFIX.length();
        if (!matches(text) || length % 5 == 1) {
            return null;
        }
        byte[] data = new byte[length / 5 * 4 + Math.max(0, length % 5 - 1)];
        for (int in = PREFIX.length(), out = 0; in < text.length(); in += 5, out += 4) {
            int size = Math.min(5, text.length() - in);
            long group = 0;
            for (int k = 0; k < 5; k++) {
                char c = k < size ? text.charAt(in + k) : 'z';
                if (c >= VALUES.length || VALUES[c] < 0) {
                    return null;
                }
                group = group * 85 + VALUES[c];
            }
            if (group > 0xffffffffL && size == 5) {
                return null;
            }
            for (int k = 0; k < size - 1; k++) {
                data[out + k] = (byte) (group >>> (24 - 8 * k));
            }
        }
        return encode(data).equals(text) ? data : null;
    }
}

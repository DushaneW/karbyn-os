package os.karbyn.common;

import java.security.GeneralSecurityException;
import java.util.Arrays;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** scrypt key derivation, RFC 7914. */
public final class Scrypt {
    private static final String HMAC = "HmacSHA256";
    private static final int HMAC_BYTES = 32;

    private Scrypt() {}

    public static byte[] derive(byte[] password, byte[] salt, int logN, int r, int p, int length)
            throws GeneralSecurityException {
        int n = 1 << logN;
        int blockWords = 32 * r;
        byte[] blocks = pbkdf2(password, salt, p * blockWords * 4);
        int[] x = new int[blockWords];
        int[] y = new int[blockWords];
        int[] v = new int[n * blockWords];
        try {
            for (int i = 0; i < p; i++) {
                int offset = i * blockWords * 4;
                load(blocks, offset, x);
                mix(x, y, v, n, r);
                store(x, blocks, offset);
            }
            return pbkdf2(password, blocks, length);
        } finally {
            Arrays.fill(blocks, (byte) 0);
            Arrays.fill(x, 0);
            Arrays.fill(y, 0);
            Arrays.fill(v, 0);
        }
    }

    /** PBKDF2-HMAC-SHA256 with the single iteration that scrypt uses. */
    private static byte[] pbkdf2(byte[] password, byte[] salt, int length)
            throws GeneralSecurityException {
        Mac mac = Mac.getInstance(HMAC);
        mac.init(new SecretKeySpec(password, HMAC));
        byte[] out = new byte[length];
        for (int block = 1, offset = 0; offset < length; block++, offset += HMAC_BYTES) {
            mac.update(salt);
            mac.update(new byte[] {
                    (byte) (block >>> 24), (byte) (block >>> 16), (byte) (block >>> 8), (byte) block});
            byte[] digest = mac.doFinal();
            System.arraycopy(digest, 0, out, offset, Math.min(HMAC_BYTES, length - offset));
        }
        return out;
    }

    private static void mix(int[] x, int[] y, int[] v, int n, int r) {
        int words = x.length;
        for (int i = 0; i < n; i++) {
            System.arraycopy(x, 0, v, i * words, words);
            blockMix(x, y, r);
            System.arraycopy(y, 0, x, 0, words);
        }
        for (int i = 0; i < n; i++) {
            int offset = (x[words - 16] & (n - 1)) * words;
            for (int k = 0; k < words; k++) {
                x[k] ^= v[offset + k];
            }
            blockMix(x, y, r);
            System.arraycopy(y, 0, x, 0, words);
        }
    }

    private static void blockMix(int[] in, int[] out, int r) {
        int[] state = Arrays.copyOfRange(in, in.length - 16, in.length);
        for (int i = 0; i < 2 * r; i++) {
            for (int k = 0; k < 16; k++) {
                state[k] ^= in[i * 16 + k];
            }
            salsa20Rounds8(state);
            System.arraycopy(state, 0, out, (i / 2 + (i % 2) * r) * 16, 16);
        }
    }

    private static void salsa20Rounds8(int[] s) {
        int x0 = s[0], x1 = s[1], x2 = s[2], x3 = s[3];
        int x4 = s[4], x5 = s[5], x6 = s[6], x7 = s[7];
        int x8 = s[8], x9 = s[9], x10 = s[10], x11 = s[11];
        int x12 = s[12], x13 = s[13], x14 = s[14], x15 = s[15];
        for (int i = 0; i < 4; i++) {
            x4 ^= Integer.rotateLeft(x0 + x12, 7);
            x8 ^= Integer.rotateLeft(x4 + x0, 9);
            x12 ^= Integer.rotateLeft(x8 + x4, 13);
            x0 ^= Integer.rotateLeft(x12 + x8, 18);
            x9 ^= Integer.rotateLeft(x5 + x1, 7);
            x13 ^= Integer.rotateLeft(x9 + x5, 9);
            x1 ^= Integer.rotateLeft(x13 + x9, 13);
            x5 ^= Integer.rotateLeft(x1 + x13, 18);
            x14 ^= Integer.rotateLeft(x10 + x6, 7);
            x2 ^= Integer.rotateLeft(x14 + x10, 9);
            x6 ^= Integer.rotateLeft(x2 + x14, 13);
            x10 ^= Integer.rotateLeft(x6 + x2, 18);
            x3 ^= Integer.rotateLeft(x15 + x11, 7);
            x7 ^= Integer.rotateLeft(x3 + x15, 9);
            x11 ^= Integer.rotateLeft(x7 + x3, 13);
            x15 ^= Integer.rotateLeft(x11 + x7, 18);
            x1 ^= Integer.rotateLeft(x0 + x3, 7);
            x2 ^= Integer.rotateLeft(x1 + x0, 9);
            x3 ^= Integer.rotateLeft(x2 + x1, 13);
            x0 ^= Integer.rotateLeft(x3 + x2, 18);
            x6 ^= Integer.rotateLeft(x5 + x4, 7);
            x7 ^= Integer.rotateLeft(x6 + x5, 9);
            x4 ^= Integer.rotateLeft(x7 + x6, 13);
            x5 ^= Integer.rotateLeft(x4 + x7, 18);
            x11 ^= Integer.rotateLeft(x10 + x9, 7);
            x8 ^= Integer.rotateLeft(x11 + x10, 9);
            x9 ^= Integer.rotateLeft(x8 + x11, 13);
            x10 ^= Integer.rotateLeft(x9 + x8, 18);
            x12 ^= Integer.rotateLeft(x15 + x14, 7);
            x13 ^= Integer.rotateLeft(x12 + x15, 9);
            x14 ^= Integer.rotateLeft(x13 + x12, 13);
            x15 ^= Integer.rotateLeft(x14 + x13, 18);
        }
        s[0] += x0; s[1] += x1; s[2] += x2; s[3] += x3;
        s[4] += x4; s[5] += x5; s[6] += x6; s[7] += x7;
        s[8] += x8; s[9] += x9; s[10] += x10; s[11] += x11;
        s[12] += x12; s[13] += x13; s[14] += x14; s[15] += x15;
    }

    private static void load(byte[] bytes, int offset, int[] words) {
        for (int i = 0; i < words.length; i++, offset += 4) {
            words[i] = (bytes[offset] & 0xff)
                    | (bytes[offset + 1] & 0xff) << 8
                    | (bytes[offset + 2] & 0xff) << 16
                    | (bytes[offset + 3] & 0xff) << 24;
        }
    }

    private static void store(int[] words, byte[] bytes, int offset) {
        for (int word : words) {
            bytes[offset++] = (byte) word;
            bytes[offset++] = (byte) (word >>> 8);
            bytes[offset++] = (byte) (word >>> 16);
            bytes[offset++] = (byte) (word >>> 24);
        }
    }
}

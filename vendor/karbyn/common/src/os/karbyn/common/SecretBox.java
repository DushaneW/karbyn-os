package os.karbyn.common;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.text.Normalizer;
import java.util.Arrays;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** AES-256-GCM with a key, or with a password through scrypt. */
public final class SecretBox {
    public static final int KEY_BYTES = 32;
    public static final int MIN_PASSWORD_LENGTH = 8;

    private static final byte VERSION = 1;
    private static final int LOG_N = 16;
    private static final int R = 8;
    private static final int P = 1;
    private static final int SALT_BYTES = 16;
    private static final int HEADER_BYTES = 4 + SALT_BYTES;
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final SecureRandom RANDOM = new SecureRandom();

    private SecretBox() {}

    public static byte[] random(int bytes) {
        byte[] random = new byte[bytes];
        RANDOM.nextBytes(random);
        return random;
    }

    /** Encrypts keys with a password. Slow on purpose. */
    public static byte[] wrap(byte[] keys, char[] password) throws GeneralSecurityException {
        byte[] header = ByteBuffer.allocate(HEADER_BYTES).put(VERSION)
                .put((byte) LOG_N).put((byte) R).put((byte) P).put(random(SALT_BYTES)).array();
        byte[] derived = derive(header, password);
        try {
            return concat(header, seal(derived, header, keys));
        } finally {
            Arrays.fill(derived, (byte) 0);
        }
    }

    /** Returns null when the password is wrong. */
    public static byte[] unwrap(byte[] wrapped, char[] password) throws GeneralSecurityException {
        if (wrapped.length < HEADER_BYTES || wrapped[0] != VERSION) {
            throw new GeneralSecurityException("unknown format");
        }
        byte[] header = Arrays.copyOf(wrapped, HEADER_BYTES);
        byte[] derived = derive(header, password);
        try {
            return open(derived, header, Arrays.copyOfRange(wrapped, HEADER_BYTES, wrapped.length));
        } catch (AEADBadTagException e) {
            return null;
        } finally {
            Arrays.fill(derived, (byte) 0);
        }
    }

    /** The context ties the data to its place, so that two pieces cannot be swapped. */
    public static byte[] seal(byte[] key, String context, byte[] plain)
            throws GeneralSecurityException {
        return seal(key, context.getBytes(StandardCharsets.UTF_8), plain);
    }

    public static byte[] open(byte[] key, String context, byte[] sealed)
            throws GeneralSecurityException {
        return open(key, context.getBytes(StandardCharsets.UTF_8), sealed);
    }

    private static byte[] seal(byte[] key, byte[] context, byte[] plain)
            throws GeneralSecurityException {
        byte[] nonce = random(NONCE_BYTES);
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"),
                new GCMParameterSpec(TAG_BITS, nonce));
        cipher.updateAAD(context);
        return concat(nonce, cipher.doFinal(plain));
    }

    private static byte[] open(byte[] key, byte[] context, byte[] sealed)
            throws GeneralSecurityException {
        if (sealed.length < NONCE_BYTES) {
            throw new AEADBadTagException();
        }
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"),
                new GCMParameterSpec(TAG_BITS, sealed, 0, NONCE_BYTES));
        cipher.updateAAD(context);
        return cipher.doFinal(sealed, NONCE_BYTES, sealed.length - NONCE_BYTES);
    }

    /** NFC, so that the same password typed on another keyboard gives the same key. */
    private static byte[] derive(byte[] header, char[] password) throws GeneralSecurityException {
        CharBuffer chars = CharBuffer.wrap(password);
        if (!Normalizer.isNormalized(chars, Normalizer.Form.NFC)) {
            chars = CharBuffer.wrap(Normalizer.normalize(chars, Normalizer.Form.NFC));
        }
        ByteBuffer encoded = StandardCharsets.UTF_8.encode(chars);
        byte[] secret = new byte[encoded.remaining()];
        encoded.get(secret);
        Arrays.fill(encoded.array(), (byte) 0);
        try {
            return Scrypt.derive(secret, Arrays.copyOfRange(header, 4, HEADER_BYTES),
                    header[1], header[2], header[3], KEY_BYTES);
        } finally {
            Arrays.fill(secret, (byte) 0);
        }
    }

    public static byte[] concat(byte[] a, byte[] b) {
        byte[] all = Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, all, a.length, b.length);
        return all;
    }
}

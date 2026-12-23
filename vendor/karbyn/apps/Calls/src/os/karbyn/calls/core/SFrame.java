package os.karbyn.calls.core;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * SFrame, RFC 9605, with the cipher suite AES_256_GCM_SHA512_128. The key id names one stream, so
 * every sender has to use its own.
 */
final class SFrame {
    private static final int CIPHER_SUITE = 5;
    private static final String HMAC = "HmacSHA512";
    private static final int HASH_BYTES = 64;
    private static final int KEY_BYTES = 32;
    private static final int NONCE_BYTES = 12;
    static final int TAG_BYTES = 16;

    private final long keyId;
    private final SecretKeySpec key;
    private final byte[] salt;
    private final Cipher cipher;

    SFrame(byte[] baseKey, long keyId) throws GeneralSecurityException {
        this.keyId = keyId;
        cipher = Cipher.getInstance("AES/GCM/NoPadding");
        byte[] secret = hmac(new byte[HASH_BYTES], baseKey);
        key = new SecretKeySpec(expand(secret, "SFrame 1.0 Secret key ", KEY_BYTES), "AES");
        salt = expand(secret, "SFrame 1.0 Secret salt ", NONCE_BYTES);
        Arrays.fill(secret, (byte) 0);
    }

    byte[] seal(long counter, byte[] metadata, byte[] plain) throws GeneralSecurityException {
        byte[] header = Header.encode(keyId, counter);
        init(Cipher.ENCRYPT_MODE, counter, header, metadata);
        byte[] sealed = Arrays.copyOf(header, header.length + plain.length + TAG_BYTES);
        cipher.doFinal(plain, 0, plain.length, sealed, header.length);
        return sealed;
    }

    /** Returns null when the frame is not authentic. */
    byte[] open(Header header, byte[] frame, byte[] metadata) throws GeneralSecurityException {
        if (header.keyId != keyId || frame.length < header.size + TAG_BYTES) {
            return null;
        }
        init(Cipher.DECRYPT_MODE, header.counter, Arrays.copyOf(frame, header.size), metadata);
        try {
            return cipher.doFinal(frame, header.size, frame.length - header.size);
        } catch (AEADBadTagException e) {
            return null;
        }
    }

    private void init(int mode, long counter, byte[] header, byte[] metadata)
            throws GeneralSecurityException {
        byte[] nonce = salt.clone();
        for (int i = 0; i < 8; i++) {
            nonce[NONCE_BYTES - 1 - i] ^= (byte) (counter >>> 8 * i);
        }
        cipher.init(mode, key, new GCMParameterSpec(TAG_BYTES * 8, nonce));
        cipher.updateAAD(header);
        cipher.updateAAD(metadata);
    }

    private byte[] expand(byte[] secret, String label, int length) throws GeneralSecurityException {
        byte[] name = label.getBytes(StandardCharsets.US_ASCII);
        byte[] info = ByteBuffer.allocate(name.length + 8 + 2 + 1)
                .put(name).putLong(keyId).putShort((short) CIPHER_SUITE)
                // The HKDF block number: both outputs are shorter than one hash.
                .put((byte) 1).array();
        return Arrays.copyOf(hmac(secret, info), length);
    }

    private static byte[] hmac(byte[] key, byte[] data) throws GeneralSecurityException {
        Mac mac = Mac.getInstance(HMAC);
        mac.init(new SecretKeySpec(key, HMAC));
        return mac.doFinal(data);
    }

    /** Key id and counter, each with a variable length. */
    static final class Header {
        final long keyId;
        final long counter;
        final int size;

        private Header(long keyId, long counter, int size) {
            this.keyId = keyId;
            this.counter = counter;
            this.size = size;
        }

        static byte[] encode(long keyId, long counter) {
            int keyBytes = extraBytes(keyId);
            int counterBytes = extraBytes(counter);
            ByteBuffer out = ByteBuffer.allocate(1 + keyBytes + counterBytes);
            out.put((byte) (field(keyId, keyBytes) << 4 | field(counter, counterBytes)));
            put(out, keyId, keyBytes);
            put(out, counter, counterBytes);
            return out.array();
        }

        /** Returns null when the frame is too short. */
        static Header parse(byte[] frame) {
            if (frame.length == 0) {
                return null;
            }
            int keyField = frame[0] >> 4 & 0xf;
            int counterField = frame[0] & 0xf;
            int keyBytes = keyField < 8 ? 0 : keyField - 7;
            int counterBytes = counterField < 8 ? 0 : counterField - 7;
            int size = 1 + keyBytes + counterBytes;
            if (frame.length < size) {
                return null;
            }
            return new Header(keyBytes == 0 ? keyField : get(frame, 1, keyBytes),
                    counterBytes == 0 ? counterField : get(frame, 1 + keyBytes, counterBytes), size);
        }

        /** Values below 8 fit in the first byte. */
        private static int extraBytes(long value) {
            return value >= 0 && value < 8 ? 0 : (71 - Long.numberOfLeadingZeros(value)) / 8;
        }

        private static int field(long value, int extraBytes) {
            return extraBytes == 0 ? (int) value : 8 | extraBytes - 1;
        }

        private static void put(ByteBuffer out, long value, int bytes) {
            for (int i = bytes - 1; i >= 0; i--) {
                out.put((byte) (value >>> 8 * i));
            }
        }

        private static long get(byte[] data, int offset, int bytes) {
            long value = 0;
            for (int i = 0; i < bytes; i++) {
                value = value << 8 | data[offset + i] & 0xff;
            }
            return value;
        }
    }
}

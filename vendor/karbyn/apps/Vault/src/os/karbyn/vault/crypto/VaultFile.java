package os.karbyn.vault.crypto;

import java.io.ByteArrayInputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.SequenceInputStream;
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

import os.karbyn.common.Scrypt;

/** Reads and writes password-encrypted files. The format is described in docs/vault-format.md. */
public final class VaultFile {
    private static final byte[] MAGIC = {'K', 'R', 'B', 'N', 'V', 'L', 'T', 1};
    private static final int SALT_BYTES = 16;
    private static final int NONCE_PREFIX_BYTES = 7;
    private static final int HEADER_BYTES = MAGIC.length + 3 + SALT_BYTES + NONCE_PREFIX_BYTES;
    private static final int CHUNK_BYTES = 64 * 1024;
    private static final int TAG_BYTES = 16;
    private static final int KEY_BYTES = 32;
    private static final int MAX_NAME_BYTES = 1024;

    private static final int LOG_N = 16;
    private static final int R = 8;
    private static final int P = 2;
    /** Bounds what a hostile header can make us allocate and compute. */
    private static final long MAX_KDF_MEMORY = 128L << 20;
    private static final int MAX_P = 8;

    private VaultFile() {}

    public static void encrypt(InputStream in, OutputStream out, String name, char[] password)
            throws IOException, GeneralSecurityException {
        byte[] nameBytes = name.getBytes(StandardCharsets.UTF_8);
        if (nameBytes.length > MAX_NAME_BYTES) {
            throw new IllegalArgumentException("file name too long");
        }
        byte[] random = new byte[SALT_BYTES + NONCE_PREFIX_BYTES];
        new SecureRandom().nextBytes(random);
        byte[] header = ByteBuffer.allocate(HEADER_BYTES)
                .put(MAGIC).put((byte) LOG_N).put((byte) R).put((byte) P).put(random).array();
        out.write(header);

        byte[] prologue = ByteBuffer.allocate(2 + nameBytes.length)
                .putShort((short) nameBytes.length).put(nameBytes).array();
        InputStream plain = new SequenceInputStream(new ByteArrayInputStream(prologue), in);
        Chunks chunks = new Chunks(header, password);
        byte[] current = new byte[CHUNK_BYTES];
        byte[] next = new byte[CHUNK_BYTES];
        try {
            int size = readFully(plain, current);
            boolean last;
            do {
                int nextSize = size == CHUNK_BYTES ? readFully(plain, next) : 0;
                last = nextSize == 0;
                out.write(chunks.process(Cipher.ENCRYPT_MODE, current, size, last));
                byte[] swap = current;
                current = next;
                next = swap;
                size = nextSize;
            } while (!last);
        } finally {
            Arrays.fill(current, (byte) 0);
            Arrays.fill(next, (byte) 0);
        }
    }

    /** An opened vault: the password is verified and the original name is known. */
    public static final class Reader implements Closeable {
        private final InputStream in;
        private final Chunks chunks;
        private final byte[] first;
        private final int contentOffset;
        private final String name;
        private byte[] current = new byte[CHUNK_BYTES + TAG_BYTES];
        private byte[] next = new byte[CHUNK_BYTES + TAG_BYTES];
        private int size;
        private boolean last;

        public Reader(InputStream in, char[] password) throws IOException, GeneralSecurityException {
            this.in = in;
            chunks = new Chunks(readHeader(in), password);
            size = readFully(in, current);
            first = nextChunk(VaultException.Reason.WRONG_PASSWORD);
            int nameLength = first.length < 2 ? -1 : (first[0] & 0xff) << 8 | (first[1] & 0xff);
            contentOffset = 2 + nameLength;
            if (nameLength < 0 || nameLength > MAX_NAME_BYTES || contentOffset > first.length) {
                throw new VaultException(VaultException.Reason.DAMAGED);
            }
            name = new String(first, 2, nameLength, StandardCharsets.UTF_8);
        }

        public String name() {
            return name;
        }

        /**
         * Writes the content; can be called once. A truncated file is only detected at the end, so
         * callers must discard the output when this throws.
         */
        public void copyTo(OutputStream out) throws IOException, GeneralSecurityException {
            out.write(first, contentOffset, first.length - contentOffset);
            while (!last) {
                byte[] plain = nextChunk(VaultException.Reason.DAMAGED);
                out.write(plain);
                Arrays.fill(plain, (byte) 0);
            }
        }

        @Override
        public void close() throws IOException {
            Arrays.fill(first, (byte) 0);
            in.close();
        }

        private byte[] nextChunk(VaultException.Reason onBadTag)
                throws IOException, GeneralSecurityException {
            if (size < TAG_BYTES) {
                throw new VaultException(VaultException.Reason.DAMAGED);
            }
            int nextSize = size == current.length ? readFully(in, next) : 0;
            last = nextSize == 0;
            byte[] plain;
            try {
                plain = chunks.process(Cipher.DECRYPT_MODE, current, size, last);
            } catch (AEADBadTagException e) {
                throw new VaultException(onBadTag);
            }
            byte[] swap = current;
            current = next;
            next = swap;
            size = nextSize;
            return plain;
        }

        private static byte[] readHeader(InputStream in) throws IOException {
            byte[] header = new byte[HEADER_BYTES];
            int version = MAGIC.length - 1;
            if (readFully(in, header) != HEADER_BYTES
                    || !Arrays.equals(Arrays.copyOf(header, version), Arrays.copyOf(MAGIC, version))) {
                throw new VaultException(VaultException.Reason.NOT_A_VAULT);
            }
            if (header[version] != MAGIC[version]) {
                throw new VaultException(VaultException.Reason.UNSUPPORTED);
            }
            return header;
        }
    }

    private static int readFully(InputStream in, byte[] buffer) throws IOException {
        int size = 0;
        while (size < buffer.length) {
            int read = in.read(buffer, size, buffer.length - size);
            if (read < 0) {
                break;
            }
            size += read;
        }
        return size;
    }

    /** AES-256-GCM over a chunk sequence; the nonce fixes each chunk's position and the last one. */
    private static final class Chunks {
        private final Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        private final byte[] header;
        private final SecretKeySpec key;
        private long index;

        Chunks(byte[] header, char[] password) throws IOException, GeneralSecurityException {
            this.header = header;
            int logN = header[MAGIC.length];
            int r = header[MAGIC.length + 1];
            int p = header[MAGIC.length + 2];
            if (logN < 1 || logN > 20 || r < 1 || p < 1 || p > MAX_P
                    || (128L * r) << logN > MAX_KDF_MEMORY) {
                throw new VaultException(VaultException.Reason.UNSUPPORTED);
            }
            byte[] secret = encode(password);
            byte[] salt = Arrays.copyOfRange(header, MAGIC.length + 3, MAGIC.length + 3 + SALT_BYTES);
            byte[] derived = null;
            try {
                derived = Scrypt.derive(secret, salt, logN, r, p, KEY_BYTES);
                key = new SecretKeySpec(derived, "AES");
            } finally {
                Arrays.fill(secret, (byte) 0);
                if (derived != null) {
                    Arrays.fill(derived, (byte) 0);
                }
            }
        }

        byte[] process(int mode, byte[] data, int size, boolean last)
                throws GeneralSecurityException {
            if (index > 0xffffffffL) {
                throw new IllegalStateException("too many chunks");
            }
            byte[] nonce = ByteBuffer.allocate(NONCE_PREFIX_BYTES + 5)
                    .put(header, HEADER_BYTES - NONCE_PREFIX_BYTES, NONCE_PREFIX_BYTES)
                    .putInt((int) index++).put((byte) (last ? 1 : 0)).array();
            cipher.init(mode, key, new GCMParameterSpec(TAG_BYTES * 8, nonce));
            cipher.updateAAD(header);
            return cipher.doFinal(data, 0, size);
        }

        /** NFC, so that the same password typed on another keyboard gives the same key. */
        private static byte[] encode(char[] password) {
            if (password.length == 0) {
                throw new IllegalArgumentException("empty password");
            }
            CharBuffer chars = CharBuffer.wrap(password);
            if (!Normalizer.isNormalized(chars, Normalizer.Form.NFC)) {
                chars = CharBuffer.wrap(Normalizer.normalize(chars, Normalizer.Form.NFC));
            }
            ByteBuffer buffer = StandardCharsets.UTF_8.encode(chars);
            byte[] bytes = new byte[buffer.remaining()];
            buffer.get(bytes);
            Arrays.fill(buffer.array(), (byte) 0);
            return bytes;
        }
    }
}

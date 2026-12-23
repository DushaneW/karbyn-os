package os.karbyn.messages.protocol;

import org.signal.libsignal.protocol.InvalidKeyException;
import org.signal.libsignal.protocol.InvalidMessageException;
import org.signal.libsignal.protocol.ecc.ECKeyPair;
import org.signal.libsignal.protocol.ecc.ECPrivateKey;
import org.signal.libsignal.protocol.ecc.ECPublicKey;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;

import os.karbyn.common.SecretBox;

/**
 * The key to the message history while it is unlocked with the app password.
 *
 * <p>Messages that arrive while the app is locked are sealed with a public key (HPKE, RFC 9180).
 * The locked app can therefore add to the history without being able to read it.
 */
public final class History {
    public static final class Created {
        public final History history;
        /** Needs the password to be opened. */
        public final byte[] wrapped;
        /** For sealIncoming(). */
        public final byte[] publicKey;

        Created(History history, byte[] wrapped, byte[] publicKey) {
            this.history = history;
            this.wrapped = wrapped;
            this.publicKey = publicKey;
        }
    }

    private static final String INFO = "karbyn incoming message";

    private final byte[] key;
    private final byte[] privateKey;

    private History(byte[] key, byte[] privateKey) {
        this.key = key;
        this.privateKey = privateKey;
    }

    public static Created create(char[] password) throws GeneralSecurityException {
        ECKeyPair pair = ECKeyPair.generate();
        History history = new History(SecretBox.random(SecretBox.KEY_BYTES),
                pair.getPrivateKey().serialize());
        return new Created(history, history.wrap(password), pair.getPublicKey().serialize());
    }

    /** Returns null when the password is wrong. */
    public static History open(byte[] wrapped, char[] password) throws GeneralSecurityException {
        byte[] keys = SecretBox.unwrap(wrapped, password);
        if (keys == null) {
            return null;
        }
        History history = new History(Arrays.copyOf(keys, SecretBox.KEY_BYTES),
                Arrays.copyOfRange(keys, SecretBox.KEY_BYTES, keys.length));
        Arrays.fill(keys, (byte) 0);
        return history;
    }

    /** The same keys under another password. */
    public byte[] wrap(char[] password) throws GeneralSecurityException {
        byte[] keys = SecretBox.concat(key, privateKey);
        try {
            return SecretBox.wrap(keys, password);
        } finally {
            Arrays.fill(keys, (byte) 0);
        }
    }

    /** The context ties a message to its conversation. */
    public byte[] seal(String context, byte[] plain) throws GeneralSecurityException {
        return SecretBox.seal(key, context, plain);
    }

    public byte[] open(String context, byte[] sealed) throws GeneralSecurityException {
        return SecretBox.open(key, context, sealed);
    }

    /** For the locked app. */
    public static byte[] sealIncoming(byte[] publicKey, String context, byte[] plain)
            throws GeneralSecurityException {
        try {
            return new ECPublicKey(publicKey)
                    .seal(plain, INFO, context.getBytes(StandardCharsets.UTF_8));
        } catch (InvalidKeyException e) {
            throw new GeneralSecurityException(e);
        }
    }

    public byte[] openIncoming(String context, byte[] sealed) throws GeneralSecurityException {
        try {
            return new ECPrivateKey(privateKey)
                    .open(sealed, INFO, context.getBytes(StandardCharsets.UTF_8));
        } catch (InvalidKeyException | InvalidMessageException | IllegalArgumentException e) {
            throw new GeneralSecurityException(e);
        }
    }

    public void destroy() {
        Arrays.fill(key, (byte) 0);
        Arrays.fill(privateKey, (byte) 0);
    }
}

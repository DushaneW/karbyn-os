package os.karbyn.messages.protocol;

import org.signal.libsignal.protocol.DuplicateMessageException;
import org.signal.libsignal.protocol.IdentityKey;
import org.signal.libsignal.protocol.IdentityKeyPair;
import org.signal.libsignal.protocol.InvalidKeyException;
import org.signal.libsignal.protocol.InvalidKeyIdException;
import org.signal.libsignal.protocol.InvalidMessageException;
import org.signal.libsignal.protocol.InvalidVersionException;
import org.signal.libsignal.protocol.LegacyMessageException;
import org.signal.libsignal.protocol.NoSessionException;
import org.signal.libsignal.protocol.SessionBuilder;
import org.signal.libsignal.protocol.SessionCipher;
import org.signal.libsignal.protocol.SignalProtocolAddress;
import org.signal.libsignal.protocol.UntrustedIdentityException;
import org.signal.libsignal.protocol.ecc.ECKeyPair;
import org.signal.libsignal.protocol.ecc.ECPublicKey;
import org.signal.libsignal.protocol.kem.KEMKeyPair;
import org.signal.libsignal.protocol.kem.KEMKeyType;
import org.signal.libsignal.protocol.kem.KEMPublicKey;
import org.signal.libsignal.protocol.message.CiphertextMessage;
import org.signal.libsignal.protocol.message.PreKeySignalMessage;
import org.signal.libsignal.protocol.message.SignalMessage;
import org.signal.libsignal.protocol.state.KyberPreKeyRecord;
import org.signal.libsignal.protocol.state.PreKeyBundle;
import org.signal.libsignal.protocol.state.PreKeyRecord;
import org.signal.libsignal.protocol.state.SignedPreKeyRecord;

import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Arrays;

import os.karbyn.common.KeyValueStore;

/**
 * Pairing and message encryption with libsignal (PQXDH, Double Ratchet, SPQR).
 *
 * <p>Pairing happens in person: one side shows an invite as QR codes, the other scans it and shows
 * an answer. The answer holds the long first message of the Signal protocol, which would take
 * 16 SMS. The inviting side then confirms with a normal encrypted SMS, and only after that can the
 * other side write. See docs/messages-protocol.md.
 *
 * <p>Not thread safe. Each call must run in one storage transaction, which has to be committed
 * before the resulting SMS is sent: sending first could reuse a message key after a crash.
 */
public final class Messenger {
    /** The other party of a pairing. */
    public static final class Peer {
        public final String id;
        public final String number;

        Peer(String id, String number) {
            this.id = id;
            this.number = number;
        }
    }

    public static final class Accepted {
        public final Peer peer;
        public final byte[] answer;

        Accepted(Peer peer, byte[] answer) {
            this.peer = peer;
            this.answer = answer;
        }
    }

    /** What an incoming SMS turned out to be. */
    public static final class Incoming {
        public enum Kind { TEXT, CALL, CONFIRMATION, DUPLICATE, UNREADABLE }

        public final Kind kind;
        /** Only set for TEXT. */
        public final String text;
        /** Only set for CALL: an invite for the Calls app. */
        public final byte[] call;

        Incoming(Kind kind, String text, byte[] call) {
            this.kind = kind;
            this.text = text;
            this.call = call;
        }

        Incoming(Kind kind) {
            this(kind, null, null);
        }
    }

    private static final byte INVITE = 1;
    private static final byte ANSWER = 2;
    private static final byte CONTENT_TEXT = 0;
    private static final byte CONTENT_CONFIRMATION = 1;
    private static final byte CONTENT_ANSWER = 2;
    private static final byte CONTENT_CALL = 3;

    private static final String PENDING_INVITE = "invite";
    private static final int INVITE_ID_BYTES = 16;
    private static final int EC_KEY_BYTES = 33;
    private static final int KYBER_KEY_BYTES = 1569;
    private static final int SIGNATURE_BYTES = 64;
    private static final int MAX_NUMBER_BYTES = 20;
    private static final int MAX_TEXT_BYTES = 1000;
    private static final int MAX_CALL_BYTES = 140;
    private static final int CIPHER_BLOCK_BYTES = 16;
    /** Everything around the padded text; the tests check that no message exceeds it. */
    private static final int MAX_OVERHEAD_BYTES = 92;

    private final KeyValueStore values;
    private final ProtocolStore store;
    private final SignalProtocolAddress self;

    public Messenger(KeyValueStore values) {
        this.values = values;
        store = new ProtocolStore(values);
        self = ProtocolStore.address(store.getIdentityKeyPair().getPublicKey());
    }

    /** Creates a one-time invite. An older unused invite stops working. */
    public byte[] createInvite(String ownNumber) {
        cancelInvite();
        IdentityKeyPair identity = store.getIdentityKeyPair();
        int id = new SecureRandom().nextInt(0xffffff) + 1;
        long now = System.currentTimeMillis();
        ECKeyPair preKey = ECKeyPair.generate();
        ECKeyPair signed = ECKeyPair.generate();
        KEMKeyPair kyber = KEMKeyPair.generate(KEMKeyType.KYBER_1024);
        byte[] signedKey = signed.getPublicKey().serialize();
        byte[] kyberKey = kyber.getPublicKey().serialize();
        byte[] signedSignature = identity.getPrivateKey().calculateSignature(signedKey);
        byte[] kyberSignature = identity.getPrivateKey().calculateSignature(kyberKey);
        store.storePreKey(id, new PreKeyRecord(id, preKey));
        store.storeSignedPreKey(id, new SignedPreKeyRecord(id, now, signed, signedSignature));
        store.storeKyberPreKey(id, new KyberPreKeyRecord(id, now, kyber, kyberSignature));

        byte[] number = encodeNumber(ownNumber);
        byte[] invite = ByteBuffer.allocate(1 + 8 + 3 * EC_KEY_BYTES + KYBER_KEY_BYTES
                        + 2 * SIGNATURE_BYTES + number.length)
                .put(INVITE)
                .putInt(store.getLocalRegistrationId())
                .putInt(id)
                .put(identity.getPublicKey().serialize())
                .put(preKey.getPublicKey().serialize())
                .put(signedKey).put(signedSignature)
                .put(kyberKey).put(kyberSignature)
                .put(number).array();
        values.put(PENDING_INVITE,
                ByteBuffer.allocate(4 + INVITE_ID_BYTES).putInt(id).put(inviteId(invite)).array());
        return invite;
    }

    public void cancelInvite() {
        byte[] pending = values.get(PENDING_INVITE);
        if (pending != null) {
            int id = ByteBuffer.wrap(pending).getInt();
            store.removePreKey(id);
            store.removeSignedPreKey(id);
            store.removeKyberPreKey(id);
            values.delete(PENDING_INVITE);
        }
    }

    /** Handles a scanned invite and returns the answer to show to the inviting side. */
    public Accepted acceptInvite(byte[] invite, String ownNumber) throws PairingException {
        try {
            ByteBuffer in = ByteBuffer.wrap(invite);
            if (in.get() != INVITE) {
                throw new PairingException("not an invite");
            }
            int registration = in.getInt();
            int id = in.getInt();
            IdentityKey identity = new IdentityKey(take(in, EC_KEY_BYTES));
            ECPublicKey preKey = new ECPublicKey(take(in, EC_KEY_BYTES));
            ECPublicKey signed = new ECPublicKey(take(in, EC_KEY_BYTES));
            byte[] signedSignature = take(in, SIGNATURE_BYTES);
            KEMPublicKey kyber = new KEMPublicKey(take(in, KYBER_KEY_BYTES));
            byte[] kyberSignature = take(in, SIGNATURE_BYTES);
            String number = decodeNumber(take(in, in.remaining()));

            SignalProtocolAddress address = peerAddress(identity);
            store.deleteSession(address);
            // SessionBuilder takes the remote address first, SessionCipher the local one.
            new SessionBuilder(store, address, self).process(new PreKeyBundle(registration, 1, id,
                    preKey, id, signed, signedSignature, identity, id, kyber, kyberSignature));
            CiphertextMessage first = new SessionCipher(store, self, address)
                    .encrypt(content(CONTENT_ANSWER, encodeNumber(ownNumber)));
            byte[] message = first.serialize();
            byte[] answer = ByteBuffer.allocate(1 + INVITE_ID_BYTES + message.length)
                    .put(ANSWER).put(inviteId(invite)).put(message).array();
            return new Accepted(new Peer(address.getName(), number), answer);
        } catch (BufferUnderflowException | InvalidKeyException | UntrustedIdentityException
                | NoSessionException e) {
            throw new PairingException("invalid invite", e);
        }
    }

    /** Handles the scanned answer to our invite. The caller must then send confirmation(). */
    public Peer finishPairing(byte[] answer) throws PairingException {
        byte[] pending = values.get(PENDING_INVITE);
        int prefix = 1 + INVITE_ID_BYTES;
        if (answer.length <= prefix || answer[0] != ANSWER) {
            throw new PairingException("not an answer");
        }
        if (pending == null || !Arrays.equals(Arrays.copyOfRange(answer, 1, prefix),
                Arrays.copyOfRange(pending, 4, pending.length))) {
            throw new PairingException("answer to another invite");
        }
        try {
            PreKeySignalMessage message =
                    new PreKeySignalMessage(Arrays.copyOfRange(answer, prefix, answer.length));
            SignalProtocolAddress address = peerAddress(message.getIdentityKey());
            store.deleteSession(address);
            byte[] content = new SessionCipher(store, self, address).decrypt(message);
            if (content.length < 1 || content[0] != CONTENT_ANSWER) {
                throw new PairingException("unexpected content");
            }
            String number = decodeNumber(Arrays.copyOfRange(content, 1, content.length));
            cancelInvite();
            return new Peer(address.getName(), number);
        } catch (InvalidMessageException | InvalidVersionException | LegacyMessageException
                | InvalidKeyException | InvalidKeyIdException | DuplicateMessageException
                | UntrustedIdentityException e) {
            throw new PairingException("invalid answer", e);
        }
    }

    public String confirmation(String peerId) throws NotPairedException {
        return encrypt(peerId, content(CONTENT_CONFIRMATION, new byte[0]));
    }

    public String encryptText(String peerId, String text) throws NotPairedException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_TEXT_BYTES) {
            throw new IllegalArgumentException("text too long");
        }
        return encrypt(peerId, content(CONTENT_TEXT, bytes));
    }

    /** Passes an invite of the Calls app on. */
    public String encryptCall(String peerId, byte[] invite) throws NotPairedException {
        if (invite.length > MAX_CALL_BYTES) {
            throw new IllegalArgumentException("invite too long");
        }
        return encrypt(peerId, content(CONTENT_CALL, invite));
    }

    public static boolean fits(String text) {
        return text.getBytes(StandardCharsets.UTF_8).length <= MAX_TEXT_BYTES;
    }

    /** Upper bound: the size of the ratchet data in a message varies. */
    public static int maxSmsCount(String text) {
        int content = 1 + text.getBytes(StandardCharsets.UTF_8).length;
        int bytes = (content / CIPHER_BLOCK_BYTES + 1) * CIPHER_BLOCK_BYTES + MAX_OVERHEAD_BYTES;
        return SmsText.smsCount(bytes);
    }

    /** Whether an SMS looks like one of ours. */
    public static boolean isEncrypted(String sms) {
        return SmsText.matches(sms);
    }

    public Incoming decrypt(String peerId, String sms) {
        byte[] data = SmsText.decode(sms);
        SignalProtocolAddress address = new SignalProtocolAddress(peerId, 1);
        if (data == null || !store.containsSession(address)) {
            return new Incoming(Incoming.Kind.UNREADABLE);
        }
        try {
            byte[] content = new SessionCipher(store, self, address).decrypt(new SignalMessage(data));
            if (content.length > 0 && content[0] == CONTENT_CONFIRMATION) {
                return new Incoming(Incoming.Kind.CONFIRMATION);
            }
            if (content.length > 0 && content[0] == CONTENT_TEXT) {
                return new Incoming(Incoming.Kind.TEXT,
                        new String(content, 1, content.length - 1, StandardCharsets.UTF_8), null);
            }
            if (content.length > 0 && content[0] == CONTENT_CALL) {
                return new Incoming(Incoming.Kind.CALL, null,
                        Arrays.copyOfRange(content, 1, content.length));
            }
        } catch (DuplicateMessageException e) {
            return new Incoming(Incoming.Kind.DUPLICATE);
        } catch (InvalidMessageException | InvalidVersionException | InvalidKeyException
                | LegacyMessageException | NoSessionException | UntrustedIdentityException e) {
            // Reported to the user as unreadable; the session itself is unchanged.
        }
        return new Incoming(Incoming.Kind.UNREADABLE);
    }

    public void forget(String peerId) {
        store.deleteAllSessions(peerId);
    }

    private String encrypt(String peerId, byte[] content) throws NotPairedException {
        SignalProtocolAddress address = new SignalProtocolAddress(peerId, 1);
        if (!store.containsSession(address)) {
            throw new NotPairedException();
        }
        try {
            CiphertextMessage message = new SessionCipher(store, self, address).encrypt(content);
            if (message.getType() != CiphertextMessage.WHISPER_TYPE) {
                // Until the confirmation arrives every message repeats the 1.7 kB key exchange.
                throw new NotPairedException();
            }
            return SmsText.encode(message.serialize());
        } catch (NoSessionException | UntrustedIdentityException e) {
            throw new NotPairedException();
        }
    }

    private SignalProtocolAddress peerAddress(IdentityKey identity) throws PairingException {
        SignalProtocolAddress address = ProtocolStore.address(identity);
        if (address.equals(self)) {
            throw new PairingException("own code");
        }
        return address;
    }

    private static byte[] content(byte type, byte[] data) {
        return ByteBuffer.allocate(1 + data.length).put(type).put(data).array();
    }

    private static byte[] take(ByteBuffer in, int size) {
        byte[] data = new byte[size];
        in.get(data);
        return data;
    }

    private static byte[] encodeNumber(String number) {
        byte[] bytes = number.getBytes(StandardCharsets.US_ASCII);
        if (!isNumber(number)) {
            throw new IllegalArgumentException("not a phone number");
        }
        return bytes;
    }

    private static String decodeNumber(byte[] bytes) throws PairingException {
        String number = new String(bytes, StandardCharsets.US_ASCII);
        if (!isNumber(number)) {
            throw new PairingException("invalid phone number");
        }
        return number;
    }

    public static boolean isNumber(String number) {
        return number.length() <= MAX_NUMBER_BYTES && number.matches("\\+?[0-9]{3,}");
    }

    private static byte[] inviteId(byte[] invite) {
        try {
            return Arrays.copyOf(MessageDigest.getInstance("SHA-256").digest(invite), INVITE_ID_BYTES);
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }
}

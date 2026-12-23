package os.karbyn.messages.protocol;

import org.signal.libsignal.protocol.IdentityKey;
import org.signal.libsignal.protocol.IdentityKeyPair;
import org.signal.libsignal.protocol.InvalidKeyException;
import org.signal.libsignal.protocol.InvalidKeyIdException;
import org.signal.libsignal.protocol.InvalidMessageException;
import org.signal.libsignal.protocol.NoSessionException;
import org.signal.libsignal.protocol.SignalProtocolAddress;
import org.signal.libsignal.protocol.ecc.ECPublicKey;
import org.signal.libsignal.protocol.groups.state.SenderKeyRecord;
import org.signal.libsignal.protocol.state.KyberPreKeyRecord;
import org.signal.libsignal.protocol.state.PreKeyRecord;
import org.signal.libsignal.protocol.state.SessionRecord;
import org.signal.libsignal.protocol.state.SignalProtocolStore;
import org.signal.libsignal.protocol.state.SignedPreKeyRecord;
import org.signal.libsignal.protocol.util.KeyHelper;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import os.karbyn.common.KeyValueStore;

/**
 * libsignal state on top of a KeyValueStore. A peer's address is its identity key, so a session can
 * never move to another identity.
 */
final class ProtocolStore implements SignalProtocolStore {
    private static final String IDENTITY = "identity";
    private static final String REGISTRATION = "registration";
    private static final String SESSION = "session/";
    private static final String PRE_KEY = "prekey/";
    private static final String SIGNED_PRE_KEY = "signed/";
    private static final String KYBER_PRE_KEY = "kyber/";

    private final KeyValueStore values;

    ProtocolStore(KeyValueStore values) {
        this.values = values;
        if (values.get(IDENTITY) == null) {
            values.put(REGISTRATION, ByteBuffer.allocate(4)
                    .putInt(KeyHelper.generateRegistrationId(false)).array());
            values.put(IDENTITY, IdentityKeyPair.generate().serialize());
        }
    }

    static SignalProtocolAddress address(IdentityKey key) {
        StringBuilder name = new StringBuilder();
        for (byte b : key.serialize()) {
            name.append(Character.forDigit(b >> 4 & 0xf, 16)).append(Character.forDigit(b & 0xf, 16));
        }
        return new SignalProtocolAddress(name.toString(), 1);
    }

    @Override
    public IdentityKeyPair getIdentityKeyPair() {
        try {
            return new IdentityKeyPair(values.get(IDENTITY));
        } catch (InvalidKeyException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public int getLocalRegistrationId() {
        return ByteBuffer.wrap(values.get(REGISTRATION)).getInt();
    }

    @Override
    public IdentityChange saveIdentity(SignalProtocolAddress address, IdentityKey key) {
        return IdentityChange.NEW_OR_UNCHANGED;
    }

    @Override
    public boolean isTrustedIdentity(SignalProtocolAddress address, IdentityKey key, Direction direction) {
        return address(key).equals(address);
    }

    @Override
    public IdentityKey getIdentity(SignalProtocolAddress address) {
        SessionRecord session = loadSession(address);
        try {
            return containsSession(address) ? session.getRemoteIdentityKey() : null;
        } catch (NoSessionException e) {
            return null;
        }
    }

    @Override
    public SessionRecord loadSession(SignalProtocolAddress address) {
        byte[] value = values.get(SESSION + address.getName());
        try {
            return value == null ? new SessionRecord() : new SessionRecord(value);
        } catch (InvalidMessageException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public List<SessionRecord> loadExistingSessions(List<SignalProtocolAddress> addresses)
            throws NoSessionException {
        List<SessionRecord> sessions = new ArrayList<>();
        for (SignalProtocolAddress address : addresses) {
            if (!containsSession(address)) {
                throw new NoSessionException(address, "no session");
            }
            sessions.add(loadSession(address));
        }
        return sessions;
    }

    @Override
    public List<Integer> getSubDeviceSessions(String name) {
        return Collections.emptyList();
    }

    @Override
    public void storeSession(SignalProtocolAddress address, SessionRecord session) {
        values.put(SESSION + address.getName(), session.serialize());
    }

    @Override
    public boolean containsSession(SignalProtocolAddress address) {
        return values.get(SESSION + address.getName()) != null;
    }

    @Override
    public void deleteSession(SignalProtocolAddress address) {
        deleteAllSessions(address.getName());
    }

    @Override
    public void deleteAllSessions(String name) {
        values.delete(SESSION + name);
    }

    @Override
    public PreKeyRecord loadPreKey(int id) throws InvalidKeyIdException {
        try {
            return new PreKeyRecord(require(PRE_KEY, id));
        } catch (InvalidMessageException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void storePreKey(int id, PreKeyRecord record) {
        values.put(PRE_KEY + id, record.serialize());
    }

    @Override
    public boolean containsPreKey(int id) {
        return values.get(PRE_KEY + id) != null;
    }

    @Override
    public void removePreKey(int id) {
        values.delete(PRE_KEY + id);
    }

    @Override
    public SignedPreKeyRecord loadSignedPreKey(int id) throws InvalidKeyIdException {
        try {
            return new SignedPreKeyRecord(require(SIGNED_PRE_KEY, id));
        } catch (InvalidMessageException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public List<SignedPreKeyRecord> loadSignedPreKeys() {
        throw new UnsupportedOperationException();
    }

    @Override
    public void storeSignedPreKey(int id, SignedPreKeyRecord record) {
        values.put(SIGNED_PRE_KEY + id, record.serialize());
    }

    @Override
    public boolean containsSignedPreKey(int id) {
        return values.get(SIGNED_PRE_KEY + id) != null;
    }

    @Override
    public void removeSignedPreKey(int id) {
        values.delete(SIGNED_PRE_KEY + id);
    }

    @Override
    public KyberPreKeyRecord loadKyberPreKey(int id) throws InvalidKeyIdException {
        try {
            return new KyberPreKeyRecord(require(KYBER_PRE_KEY, id));
        } catch (InvalidMessageException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public List<KyberPreKeyRecord> loadKyberPreKeys() {
        throw new UnsupportedOperationException();
    }

    @Override
    public void storeKyberPreKey(int id, KyberPreKeyRecord record) {
        values.put(KYBER_PRE_KEY + id, record.serialize());
    }

    @Override
    public boolean containsKyberPreKey(int id) {
        return values.get(KYBER_PRE_KEY + id) != null;
    }

    /** Every invite has its own Kyber key, so it is gone after the first use. */
    @Override
    public void markKyberPreKeyUsed(int id, int signedPreKeyId, ECPublicKey baseKey) {
        removeKyberPreKey(id);
    }

    void removeKyberPreKey(int id) {
        values.delete(KYBER_PRE_KEY + id);
    }

    @Override
    public void storeSenderKey(SignalProtocolAddress sender, UUID distribution, SenderKeyRecord record) {
        throw new UnsupportedOperationException();
    }

    @Override
    public SenderKeyRecord loadSenderKey(SignalProtocolAddress sender, UUID distribution) {
        throw new UnsupportedOperationException();
    }

    private byte[] require(String prefix, int id) throws InvalidKeyIdException {
        byte[] value = values.get(prefix + id);
        if (value == null) {
            throw new InvalidKeyIdException("no key " + prefix + id);
        }
        return value;
    }
}

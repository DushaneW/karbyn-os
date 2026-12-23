package os.karbyn.calls.core;

import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Map;

/**
 * Encrypts one outgoing stream and decrypts those of the others. All packets have the same size,
 * whatever they contain, so the relay learns nothing from it. Not thread safe per direction.
 */
final class MediaCrypto {
    static final int MAX_DATA_BYTES = 80;
    /** Type, length and data. */
    private static final int PLAIN_BYTES = 2 + MAX_DATA_BYTES;
    private static final int MAX_STREAMS = 32;
    private static final byte[] NO_METADATA = {};

    static final byte AUDIO = 0;
    static final byte BYE = 1;

    static final class Packet {
        final long stream;
        final long counter;
        final byte type;
        final byte[] data;

        Packet(long stream, long counter, byte type, byte[] data) {
            this.stream = stream;
            this.counter = counter;
            this.type = type;
            this.data = data;
        }
    }

    private static final class Incoming {
        final SFrame frames;
        final ReplayWindow window = new ReplayWindow();

        Incoming(SFrame frames) {
            this.frames = frames;
        }
    }

    private final byte[] key;
    private final long ownStream;
    private final SFrame outgoing;
    private final Map<Long, Incoming> incoming = new HashMap<>();
    private long counter;

    /** A random stream id for every start: joining again must never repeat a nonce. */
    MediaCrypto(byte[] key) throws GeneralSecurityException {
        this.key = key;
        ownStream = new SecureRandom().nextLong();
        outgoing = new SFrame(key, ownStream);
    }

    byte[] seal(byte type, byte[] data, int length) throws GeneralSecurityException {
        if (length > MAX_DATA_BYTES) {
            throw new IllegalArgumentException("packet of " + length + " bytes");
        }
        byte[] plain = new byte[PLAIN_BYTES];
        plain[0] = type;
        plain[1] = (byte) length;
        System.arraycopy(data, 0, plain, 2, length);
        // From the third byte on, so that the header does not grow during a call.
        return outgoing.seal(0x1000000L + counter++, NO_METADATA, plain);
    }

    /** Returns null for forged, repeated and own packets. */
    Packet open(byte[] frame) throws GeneralSecurityException {
        SFrame.Header header = SFrame.Header.parse(frame);
        if (header == null || header.keyId == ownStream) {
            return null;
        }
        Incoming stream = incoming.get(header.keyId);
        boolean known = stream != null;
        if (!known) {
            if (incoming.size() >= MAX_STREAMS) {
                return null;
            }
            stream = new Incoming(new SFrame(key, header.keyId));
        }
        if (!stream.window.isNew(header.counter)) {
            return null;
        }
        byte[] plain = stream.frames.open(header, frame, NO_METADATA);
        if (plain == null || plain.length != PLAIN_BYTES || (plain[1] & 0xff) > MAX_DATA_BYTES) {
            return null;
        }
        if (!known) {
            incoming.put(header.keyId, stream);
        }
        stream.window.accept(header.counter);
        byte[] data = new byte[plain[1] & 0xff];
        System.arraycopy(plain, 2, data, 0, data.length);
        return new Packet(header.keyId, header.counter, plain[0], data);
    }

    /** Remembers which of the last 64 counters were seen. */
    static final class ReplayWindow {
        private long highest = -1;
        private long seen;

        boolean isNew(long counter) {
            if (counter < 0) {
                return false;
            }
            long age = highest - counter;
            return age < 0 || age < 64 && (seen >>> age & 1) == 0;
        }

        void accept(long counter) {
            long ahead = counter - highest;
            if (ahead > 0) {
                seen = ahead >= 64 ? 1 : seen << ahead | 1;
                highest = counter;
            } else {
                seen |= 1L << -ahead;
            }
        }
    }
}

package os.karbyn.calls.core;

import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** What both sides need for one call. It travels in an encrypted SMS and is never stored. */
public final class Invite {
    private static final byte VERSION = 1;
    private static final int SECRET_BYTES = 32;
    private static final int ROOM_BYTES = 16;
    private static final int MAX_RELAY_BYTES = 90;
    /** An SMS can be late; ringing much later than the caller waits would only confuse. */
    private static final long VALID_SECONDS = 90;
    private static final long CLOCK_ERROR_SECONDS = 120;

    public final Relay relay;
    private final byte[] secret;
    private final long time;

    private Invite(Relay relay, byte[] secret, long time) {
        this.relay = relay;
        this.secret = secret;
        this.time = time;
    }

    public static Invite create(Relay relay, long now) {
        byte[] secret = new byte[SECRET_BYTES];
        new SecureRandom().nextBytes(secret);
        return new Invite(relay, secret, now / 1000);
    }

    /** Returns null for anything that encode() cannot have produced. */
    public static Invite decode(byte[] data) {
        try {
            ByteBuffer in = ByteBuffer.wrap(data);
            if (in.get() != VERSION) {
                return null;
            }
            long time = in.getInt() & 0xffffffffL;
            byte[] secret = new byte[SECRET_BYTES];
            in.get(secret);
            byte[] relay = new byte[in.remaining()];
            in.get(relay);
            Relay parsed = relay.length > MAX_RELAY_BYTES ? null
                    : Relay.parse(new String(relay, StandardCharsets.US_ASCII));
            return parsed == null ? null : new Invite(parsed, secret, time);
        } catch (BufferUnderflowException e) {
            return null;
        }
    }

    public byte[] encode() {
        byte[] name = relay.toString().getBytes(StandardCharsets.US_ASCII);
        return ByteBuffer.allocate(5 + SECRET_BYTES + name.length)
                .put(VERSION).putInt((int) time).put(secret).put(name).array();
    }

    /** Two phones never agree exactly on the time, so this is generous. */
    public boolean isCurrent(long now) {
        long age = now / 1000 - time;
        return age >= -CLOCK_ERROR_SECONDS && age <= VALID_SECONDS + CLOCK_ERROR_SECONDS;
    }

    /** Tells the relay who belongs together and nothing about the keys. */
    byte[] room() {
        return Arrays.copyOf(derive("karbyn call room"), ROOM_BYTES);
    }

    byte[] mediaKey() {
        return derive("karbyn call media");
    }

    public void destroy() {
        Arrays.fill(secret, (byte) 0);
    }

    private byte[] derive(String label) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return mac.doFinal(label.getBytes(StandardCharsets.US_ASCII));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}

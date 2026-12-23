package os.karbyn.calls.core;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** The network side of one call: joins the room on the relay and exchanges encrypted packets. */
public final class CallSession {
    /** Runs on the network thread. */
    public interface Listener {
        /** The relay answers. */
        void onConnected();

        void onPeerJoined();

        /** Also without joining before: that is how a call is declined. */
        void onPeerLeft();

        /** The relay cannot be reached, or the room is full. */
        void onFailed();
    }

    /** One other person's audio. */
    public static final class Stream {
        final JitterBuffer buffer = new JitterBuffer();
        volatile long seen;
    }

    private static final byte JOIN = 1;
    private static final byte CHALLENGE = 2;
    private static final byte JOINED = 3;
    private static final byte MEDIA = 4;
    private static final byte LEAVE = 5;
    private static final byte FULL = 6;
    private static final int COOKIE_BYTES = 16;
    private static final int CODE_BYTES = 22;
    private static final int MAX_PACKET_BYTES = 256;

    private static final int POLL_MILLIS = 250;
    private static final long FIRST_JOIN_MILLIS = 500;
    /** Keeps the way through routers open and shows whether the relay is still there. */
    private static final long REJOIN_MILLIS = 2000;
    /** After this long without any packet the network has probably changed. */
    private static final long QUIET_MILLIS = 5000;
    private static final long CONNECT_MILLIS = 15000;
    /** Time to get from one network to another during a call. */
    private static final long LOST_MILLIS = 30000;
    private static final long INTERRUPTED_MILLIS = 1500;

    private final Relay relay;
    private final byte[] room;
    private final MediaCrypto crypto;
    private final Listener listener;
    private final Map<Long, Stream> streams = new ConcurrentHashMap<>();
    private final Set<Long> gone = new HashSet<>();
    private final Thread thread = new Thread(this::run, "call-network");
    private volatile DatagramSocket socket;
    private volatile boolean closed;
    private volatile boolean connected;
    private volatile boolean declining;
    private byte[] cookie = new byte[COOKIE_BYTES];
    private boolean wasConnected;
    private long lastJoin;
    private long lastPacket;

    public CallSession(Invite invite, Listener listener) throws GeneralSecurityException {
        relay = invite.relay;
        room = invite.room();
        crypto = new MediaCrypto(invite.mediaKey());
        this.listener = listener;
    }

    public void start() {
        thread.start();
    }

    /** Turns the call down as soon as the relay answers. */
    public void decline() {
        declining = true;
        start();
    }

    /**
     * Can be called from the audio thread. Packets are dropped until the relay has answered, and
     * when the codec exceeds the fixed size.
     */
    public void sendAudio(byte[] data, int length) {
        if (connected && length <= MediaCrypto.MAX_DATA_BYTES) {
            send(MediaCrypto.AUDIO, data, length);
        }
    }

    /** Tells the others and closes the connection. */
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        new Thread(() -> {
            // UDP packets get lost, so say it more than once.
            for (int i = 0; i < 3 && connected; i++) {
                send(MediaCrypto.BYE, new byte[0], 0);
            }
            transmit(new byte[] {LEAVE});
            DatagramSocket open = socket;
            if (open != null) {
                open.close();
            }
        }, "call-close").start();
    }

    /** Whether nothing can be heard at the moment because of the network. */
    public boolean isInterrupted() {
        for (Stream stream : streams.values()) {
            if (now() - stream.seen < INTERRUPTED_MILLIS) {
                return false;
            }
        }
        return true;
    }

    public Collection<Stream> streams() {
        return streams.values();
    }

    private void run() {
        lastPacket = now();
        byte[] buffer = new byte[MAX_PACKET_BYTES];
        while (!closed) {
            try {
                if (socket == null) {
                    open();
                }
                long wait = connected ? REJOIN_MILLIS : FIRST_JOIN_MILLIS;
                if (now() - lastJoin >= wait) {
                    join();
                }
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                socket.receive(packet);
                lastPacket = now();
                receive(Arrays.copyOf(buffer, packet.getLength()));
            } catch (SocketTimeoutException e) {
                // Nothing arrived for a moment; the checks below still have to run.
            } catch (IOException | GeneralSecurityException e) {
                reopenLater();
            }
            dropLostPeers();
            long quiet = now() - lastPacket;
            if (connected && quiet > QUIET_MILLIS) {
                reopenLater();
            }
            if (!connected && quiet > (wasConnected ? LOST_MILLIS : CONNECT_MILLIS) && !closed) {
                listener.onFailed();
                close();
            }
        }
    }

    private void open() throws IOException {
        DatagramSocket fresh = new DatagramSocket();
        fresh.setSoTimeout(POLL_MILLIS);
        fresh.connect(InetAddress.getByName(relay.host), relay.port);
        lastJoin = 0;
        socket = fresh;
    }

    /** The network changed or is gone: start over with a new socket. */
    private void reopenLater() {
        DatagramSocket old = socket;
        socket = null;
        connected = false;
        if (old != null) {
            old.close();
        }
        try {
            Thread.sleep(POLL_MILLIS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void join() {
        lastJoin = now();
        byte[] code = Arrays.copyOf(relay.code.getBytes(StandardCharsets.US_ASCII), CODE_BYTES);
        transmit(ByteBuffer.allocate(1 + room.length + COOKIE_BYTES + CODE_BYTES)
                .put(JOIN).put(room).put(cookie).put(code).array());
    }

    private void receive(byte[] packet) throws GeneralSecurityException {
        if (packet.length == 0) {
            return;
        }
        switch (packet[0]) {
            case CHALLENGE:
                if (packet.length == 1 + COOKIE_BYTES) {
                    cookie = Arrays.copyOfRange(packet, 1, packet.length);
                    join();
                }
                break;
            case JOINED:
                if (!connected) {
                    connected = true;
                    wasConnected = true;
                    listener.onConnected();
                    if (declining) {
                        close();
                    }
                }
                break;
            case FULL:
                if (!connected) {
                    listener.onFailed();
                    close();
                }
                break;
            case MEDIA:
                media(crypto.open(Arrays.copyOfRange(packet, 1, packet.length)));
                break;
            default:
                break;
        }
    }

    private void media(MediaCrypto.Packet packet) {
        if (packet == null) {
            return;
        }
        if (packet.type == MediaCrypto.BYE) {
            streams.remove(packet.stream);
            if (gone.add(packet.stream)) {
                listener.onPeerLeft();
            }
            return;
        }
        if (packet.type != MediaCrypto.AUDIO || gone.contains(packet.stream)) {
            return;
        }
        Stream stream = streams.get(packet.stream);
        boolean joined = stream == null;
        if (joined) {
            stream = new Stream();
        }
        stream.seen = now();
        stream.buffer.put(packet.counter, packet.data);
        if (joined) {
            streams.put(packet.stream, stream);
            listener.onPeerJoined();
        }
    }

    private void dropLostPeers() {
        List<Long> lost = new ArrayList<>();
        for (Map.Entry<Long, Stream> entry : streams.entrySet()) {
            if (now() - entry.getValue().seen > LOST_MILLIS) {
                lost.add(entry.getKey());
            }
        }
        for (Long id : lost) {
            streams.remove(id);
            listener.onPeerLeft();
        }
    }

    private void send(byte type, byte[] data, int length) {
        try {
            byte[] frame;
            synchronized (crypto) {
                frame = crypto.seal(type, data, length);
            }
            transmit(ByteBuffer.allocate(1 + frame.length).put(MEDIA).put(frame).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private void transmit(byte[] packet) {
        DatagramSocket open = socket;
        if (open == null) {
            return;
        }
        try {
            open.send(new DatagramPacket(packet, packet.length));
        } catch (IOException e) {
            // Lost like any other packet. The network thread notices when the socket is broken.
        }
    }

    private static long now() {
        return System.nanoTime() / 1_000_000;
    }
}

package os.karbyn.calls.core;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Plain main(). With a relay address as argument it also tests calls through that relay. */
public final class CallTest {
    private static final int RATE = 48000;
    private static final int FRAME = 960;

    private static int checks;

    public static void main(String[] args) throws Exception {
        sframeVectors();
        invites();
        packets();
        jitterBuffer();
        concealer();
        voiceChanger();
        if (args.length == 1) {
            throughRelay(Relay.parse(args[0]));
        }
        System.out.println(checks + " checks passed");
    }

    /** From the test vectors of RFC 9605. */
    private static void sframeVectors() throws Exception {
        SFrame sframe = new SFrame(hex("000102030405060708090a0b0c0d0e0f"), 0x123);
        byte[] metadata = hex("4945544620534672616d65205747");
        byte[] plain = hex("64726166742d696574662d736672616d652d656e63");
        byte[] sealed = hex("990123456794f509d36e9beacb0e261d99c7d1e972f1fed787d4049f17ca21353c1cc24d56ceabced279");
        check("RFC encryption", Arrays.equals(sealed, sframe.seal(0x4567, metadata, plain)));
        check("RFC decryption", Arrays.equals(plain,
                sframe.open(SFrame.Header.parse(sealed), sealed, metadata)));
        check("RFC header", Arrays.equals(hex("00"), SFrame.Header.encode(0, 0))
                && Arrays.equals(hex("01"), SFrame.Header.encode(0, 1))
                && Arrays.equals(hex("08ff"), SFrame.Header.encode(0, 255))
                && Arrays.equals(hex("9901000100"), SFrame.Header.encode(256, 256)));
        Random random = new Random(1);
        for (int i = 0; i < 2000; i++) {
            long id = random.nextLong() >>> random.nextInt(64);
            long counter = random.nextLong() >>> 1 + random.nextInt(63);
            byte[] encoded = SFrame.Header.encode(id, counter);
            SFrame.Header header = SFrame.Header.parse(encoded);
            check("header round trip", header.keyId == id && header.counter == counter
                    && header.size == encoded.length);
        }
    }

    private static void invites() {
        Relay relay = Relay.parse("relay.example.org:4700/abcdEFGH1234");
        check("relay", relay.host.equals("relay.example.org") && relay.port == 4700);
        check("default port", Relay.parse("10.0.2.2/abcdefgh").toString().equals("10.0.2.2/abcdefgh"));
        check("IPv6", Relay.parse("[2001:db8::1]:99/abcdefgh").port == 99);
        for (String bad : new String[] {"", "host", "host/short", "host:0/abcdefgh", "host:70000/abcdefgh",
                "ho st/abcdefgh", "host/abc defgh", "a/b/abcdefgh"}) {
            check("rejects relay " + bad, Relay.parse(bad) == null);
        }
        long now = 1_800_000_000_000L;
        Invite invite = Invite.create(relay, now);
        Invite copy = Invite.decode(invite.encode());
        check("invite round trip", Arrays.equals(copy.mediaKey(), invite.mediaKey())
                && Arrays.equals(copy.room(), invite.room())
                && copy.relay.toString().equals(relay.toString()));
        check("invite fits in two SMS", invite.encode().length <= 140);
        check("current", copy.isCurrent(now + 60_000) && copy.isCurrent(now - 60_000));
        check("expired", !copy.isCurrent(now + 600_000) && !copy.isCurrent(now - 600_000));
        check("room and key are unrelated", !Arrays.equals(copy.room(), Arrays.copyOf(copy.mediaKey(), 16)));
        Random random = new Random(2);
        for (int i = 0; i < 2000; i++) {
            byte[] data = new byte[random.nextInt(140)];
            random.nextBytes(data);
            Invite.decode(data);
            byte[] cut = Arrays.copyOf(invite.encode(), random.nextInt(37));
            check("cut invite", Invite.decode(cut) == null);
        }
    }

    private static void packets() throws Exception {
        byte[] key = Invite.create(Relay.parse("a/abcdefgh"), 0).mediaKey();
        MediaCrypto alice = new MediaCrypto(key);
        MediaCrypto bob = new MediaCrypto(key);
        byte[] data = {1, 2, 3};
        byte[] first = alice.seal(MediaCrypto.AUDIO, data, 3);
        byte[] silent = alice.seal(MediaCrypto.AUDIO, new byte[0], 0);
        byte[] bye = alice.seal(MediaCrypto.BYE, new byte[0], 0);
        check("all packets look the same", first.length == silent.length && first.length == bye.length);
        check("own packet", alice.open(first) == null);
        for (int i = 0; i < first.length; i++) {
            byte[] forged = first.clone();
            forged[i] ^= 1;
            check("forged at " + i, bob.open(forged) == null);
        }
        check("wrong key", new MediaCrypto(new byte[32]).open(first) == null);
        MediaCrypto.Packet packet = bob.open(first);
        check("audio", packet.type == MediaCrypto.AUDIO && Arrays.equals(packet.data, data));
        check("repeated", bob.open(first) == null);
        check("bye", bob.open(bye).type == MediaCrypto.BYE);
        check("late", bob.open(silent) != null && bob.open(silent) == null);
        byte[] old = alice.seal(MediaCrypto.AUDIO, data, 3);
        for (int i = 0; i < 64; i++) {
            bob.open(alice.seal(MediaCrypto.AUDIO, data, 3));
        }
        check("too old", bob.open(old) == null);
        Random random = new Random(3);
        for (int i = 0; i < 5000; i++) {
            byte[] noise = new byte[random.nextInt(200)];
            random.nextBytes(noise);
            check("noise", bob.open(noise) == null);
        }
        check("forged streams do not fill the table",
                bob.open(new MediaCrypto(key).seal(MediaCrypto.AUDIO, data, 3)) != null);
    }

    private static void jitterBuffer() {
        int[][] networks = {{40, 0, 0}, {40, 30, 0}, {60, 80, 2}, {100, 150, 5}, {80, 40, 15}};
        for (int[] network : networks) {
            Random random = new Random(4);
            JitterBuffer buffer = new JitterBuffer();
            PriorityQueue<long[]> wire = new PriorityQueue<>((a, b) -> Long.compare(a[0], b[0]));
            int frames = 6000;
            for (int i = 0; i < frames; i++) {
                if (random.nextInt(100) >= network[2]) {
                    double late = Math.abs(random.nextGaussian()) / 2 * network[1];
                    wire.add(new long[] {(long) (i * 20 + network[0] + late), i});
                }
            }
            int played = 0;
            int gaps = 0;
            long last = -1;
            long delaySum = 0;
            for (int tick = 0; tick < frames; tick++) {
                while (!wire.isEmpty() && wire.peek()[0] <= tick * 20L) {
                    long[] packet = wire.poll();
                    buffer.put(packet[1], new byte[] {(byte) packet[1], (byte) (packet[1] >> 8)});
                }
                JitterBuffer.Result result = buffer.next();
                if (result == JitterBuffer.Result.FRAME) {
                    int number = buffer.frame()[0] & 0xff | (buffer.frame()[1] & 0xff) << 8;
                    check("in order", number > last);
                    last = number;
                    played++;
                    delaySum += tick - number;
                } else if (tick > 50) {
                    gaps++;
                }
            }
            double heard = 100.0 * played / frames;
            long delay = 20 * delaySum / played;
            System.out.printf("delay %d ms, jitter %d ms, loss %d %%: heard %.1f %%, total delay %d ms%n",
                    network[0], network[1], network[2], heard, delay);
            check("enough is heard", heard > 97 - network[2]);
            check("delay stays usable", delay < network[0] + 3 * network[1] + 120);
            check("gaps", gaps < frames * (network[2] + 4) / 100);
        }
        JitterBuffer buffer = new JitterBuffer();
        for (int i = 0; i < 10; i++) {
            buffer.put(i, new byte[0]);
        }
        buffer.put(1_000_000, new byte[0]);
        int ticks = 0;
        while (buffer.next() != JitterBuffer.Result.WAITING && ticks < 200) {
            ticks++;
        }
        check("a jump of the counter does not stall playback", ticks < 60);
    }

    private static void concealer() {
        Concealer concealer = new Concealer(FRAME);
        short[] tone = new short[FRAME * 3];
        for (int i = 0; i < tone.length; i++) {
            tone[i] = (short) (9000 * Math.sin(2 * Math.PI * 200 * i / RATE));
        }
        short[] good = Arrays.copyOf(tone, FRAME);
        concealer.good(good);
        short[] gap = new short[FRAME];
        concealer.fill(gap);
        check("no step into the gap", Math.abs(gap[0] - good[FRAME - 1]) < 600);
        double first = energy(gap);
        for (int i = 0; i < 8; i++) {
            concealer.fill(gap);
        }
        check("fades to silence", first > 0 && energy(gap) == 0);
        short[] next = Arrays.copyOfRange(tone, FRAME * 2, FRAME * 3);
        concealer.good(next);
        check("smooth return", next[0] == 0);
    }

    private static void voiceChanger() {
        for (double pitch : new double[] {95, 130, 210}) {
            for (VoiceChanger.Mode mode : VoiceChanger.Mode.values()) {
                VoiceChanger changer = new VoiceChanger(RATE);
                changer.setMode(mode);
                short[] in = voice(pitch, RATE * 3);
                short[] out = new short[in.length];
                long start = System.nanoTime();
                for (int i = 0; i + FRAME <= in.length; i += FRAME) {
                    short[] frame = Arrays.copyOfRange(in, i, i + FRAME);
                    changer.process(frame);
                    System.arraycopy(frame, 0, out, i, FRAME);
                }
                double millis = (System.nanoTime() - start) / 1e6 / (in.length / FRAME);
                short[] middle = Arrays.copyOfRange(out, RATE, RATE * 2);
                double level = Math.sqrt(energy(middle) / energy(Arrays.copyOfRange(in, RATE, RATE * 2)));
                check(mode + " level " + level, level > 0.5 && level < 1.5);
                check("fast enough: " + millis, millis < 5);
                if (mode == VoiceChanger.Mode.OFF) {
                    check("off changes nothing", Arrays.equals(in, out));
                    continue;
                }
                if (mode != VoiceChanger.Mode.ROBOT) {
                    double heard = pitchOf(middle);
                    check(mode + " of " + pitch + " Hz gives " + heard,
                            Math.abs(heard / pitch / changer.speed() - 1) < 0.06);
                }
                check(mode + " has no clicks", biggestStep(middle) < 2.2 * biggestStep(in));
            }
        }
        VoiceChanger one = new VoiceChanger(RATE);
        VoiceChanger two = new VoiceChanger(RATE);
        one.setMode(VoiceChanger.Mode.LOW);
        two.setMode(VoiceChanger.Mode.LOW);
        check("different every time", one.speed() != two.speed());
    }

    private static void throughRelay(Relay relay) throws Exception {
        Invite invite = Invite.create(relay, System.currentTimeMillis());
        int people = 10;
        AtomicInteger joined = new AtomicInteger();
        AtomicInteger left = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();
        CountDownLatch connected = new CountDownLatch(people);
        List<CallSession> sessions = new ArrayList<>();
        for (int i = 0; i < people; i++) {
            sessions.add(session(invite, connected, joined, left, failed));
        }
        check("everybody connects", connected.await(10, TimeUnit.SECONDS));
        for (int i = 0; i < 100; i++) {
            for (int k = 0; k < people; k++) {
                sessions.get(k).sendAudio(new byte[] {(byte) k, (byte) i}, 2);
            }
            Thread.sleep(20);
        }
        Thread.sleep(200);
        check("everybody hears everybody: " + joined, joined.get() == people * (people - 1));
        int frames = 0;
        for (CallSession session : sessions) {
            check("streams", session.streams().size() == people - 1);
            for (CallSession.Stream stream : session.streams()) {
                while (stream.buffer.next() == JitterBuffer.Result.FRAME) {
                    frames++;
                }
            }
        }
        check("audio arrives", frames >= people * (people - 1) * 30);

        CallSession eleventh = session(invite, new CountDownLatch(1), joined, left, failed);
        Thread.sleep(1000);
        check("an eleventh person is refused", failed.get() == 1 && eleventh.streams().isEmpty());

        sessions.get(0).close();
        Thread.sleep(500);
        check("the others notice who leaves: " + left, left.get() == people - 1);

        CallSession declining = new CallSession(invite, listener(new CountDownLatch(1), joined, new AtomicInteger(), failed));
        declining.decline();
        Thread.sleep(1500);
        check("the others notice who declines: " + left, left.get() == 2 * (people - 1));

        CountDownLatch outside = new CountDownLatch(1);
        CallSession stranger = session(Invite.create(relay, 0), outside, new AtomicInteger(), left, failed);
        check("another call connects", outside.await(5, TimeUnit.SECONDS));
        sessions.get(1).sendAudio(new byte[] {1}, 1);
        Thread.sleep(300);
        check("other calls hear nothing", stranger.streams().isEmpty());
        stranger.close();

        CountDownLatch never = new CountDownLatch(1);
        CallSession wrong = session(Invite.create(Relay.parse(relay.host + ":" + relay.port + "/wrong-code"), 0),
                never, joined, left, failed);
        check("wrong access code gets no answer", !never.await(2, TimeUnit.SECONDS));
        wrong.close();
        relayIgnoresStrangers(relay, invite);
        for (CallSession session : sessions) {
            session.close();
        }
    }

    /** Packets without a finished join must not reach the room or be answered with more data. */
    private static void relayIgnoresStrangers(Relay relay, Invite invite) throws Exception {
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.setSoTimeout(500);
            socket.connect(new InetSocketAddress(relay.host, relay.port));
            byte[] join = new byte[55];
            join[0] = 1;
            System.arraycopy(invite.room(), 0, join, 1, 16);
            System.arraycopy(relay.code.getBytes("US-ASCII"), 0, join, 33, relay.code.length());
            socket.send(new DatagramPacket(join, join.length));
            DatagramPacket answer = new DatagramPacket(new byte[300], 300);
            socket.receive(answer);
            check("challenge", answer.getData()[0] == 2 && answer.getLength() < join.length);
            socket.send(new DatagramPacket(new byte[] {4, 1, 2, 3}, 4));
            try {
                socket.receive(answer);
                check("stranger got a packet", false);
            } catch (java.net.SocketTimeoutException e) {
                checks++;
            }
        }
    }

    private static CallSession session(Invite invite, CountDownLatch connected, AtomicInteger joined,
            AtomicInteger left, AtomicInteger failed) throws Exception {
        CallSession session = new CallSession(invite, listener(connected, joined, left, failed));
        session.start();
        return session;
    }

    private static CallSession.Listener listener(CountDownLatch connected, AtomicInteger joined,
            AtomicInteger left, AtomicInteger failed) {
        return new CallSession.Listener() {
            @Override
            public void onConnected() {
                connected.countDown();
            }

            @Override
            public void onPeerJoined() {
                joined.incrementAndGet();
            }

            @Override
            public void onPeerLeft() {
                left.incrementAndGet();
            }

            @Override
            public void onFailed() {
                failed.incrementAndGet();
            }
        };
    }

    /** Harmonics with two formants, roughly like a vowel. */
    private static short[] voice(double pitch, int samples) {
        double[] sum = new double[samples];
        for (int harmonic = 1; harmonic * pitch < 4000; harmonic++) {
            double frequency = harmonic * pitch;
            double level = 1 / (1 + Math.pow((frequency - 500) / 200, 2))
                    + 0.5 / (1 + Math.pow((frequency - 1500) / 250, 2)) + 0.05;
            for (int i = 0; i < samples; i++) {
                sum[i] += level * Math.sin(2 * Math.PI * frequency * i / RATE + harmonic);
            }
        }
        short[] pcm = new short[samples];
        for (int i = 0; i < samples; i++) {
            pcm[i] = (short) (sum[i] * 4000);
        }
        return pcm;
    }

    private static double pitchOf(short[] pcm) {
        int best = 0;
        double bestScore = 0;
        for (int lag = RATE / 450; lag < RATE / 55; lag++) {
            double product = 0;
            double energy = 1;
            for (int i = 0; i < RATE / 4; i += 2) {
                product += (double) pcm[i] * pcm[i + lag];
                energy += (double) pcm[i + lag] * pcm[i + lag];
            }
            double score = product / Math.sqrt(energy);
            // A multiple of the period fits as well; prefer the shortest.
            if (score > bestScore * 1.03) {
                bestScore = score;
                best = lag;
            }
        }
        return (double) RATE / best;
    }

    private static double energy(short[] pcm) {
        double sum = 0;
        for (short sample : pcm) {
            sum += (double) sample * sample;
        }
        return sum;
    }

    private static int biggestStep(short[] pcm) {
        int biggest = 0;
        for (int i = 1; i < pcm.length; i++) {
            biggest = Math.max(biggest, Math.abs(pcm[i] - pcm[i - 1]));
        }
        return biggest;
    }

    private static byte[] hex(String text) {
        byte[] data = new byte[text.length() / 2];
        for (int i = 0; i < data.length; i++) {
            data[i] = (byte) Integer.parseInt(text.substring(2 * i, 2 * i + 2), 16);
        }
        return data;
    }

    private static void check(String what, boolean ok) {
        if (!ok) {
            throw new AssertionError(what);
        }
        checks++;
    }
}

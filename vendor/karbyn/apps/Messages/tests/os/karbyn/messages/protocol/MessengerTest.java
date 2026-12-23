package os.karbyn.messages.protocol;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import os.karbyn.common.Attempts;
import os.karbyn.common.KeyValueStore;

/** Plain main() so that it runs without a test framework. */
public final class MessengerTest {
    private static final String ALICE_NUMBER = "+48500100200";
    private static final String BOB_NUMBER = "+48600300400";

    private static final int PICTURE = 800;

    private static int checks;

    public static void main(String[] args) throws Exception {
        smsText();
        qrFrames();
        qrCodesSurviveCamera();
        pairing();
        conversation();
        lostReorderedAndRepeated();
        rejectsForgeries();
        malformedInput();
        crashBeforeCommit();
        pairingAgain();
        smsCount();
        history();
        attempts();
        System.out.println(checks + " checks passed");
    }

    /** In-memory storage with the transaction semantics that the app gets from SQLite. */
    private static final class Memory implements KeyValueStore {
        private Map<String, byte[]> values = new HashMap<>();

        @Override
        public byte[] get(String key) {
            byte[] value = values.get(key);
            return value == null ? null : value.clone();
        }

        @Override
        public void put(String key, byte[] value) {
            values.put(key, value.clone());
        }

        @Override
        public void delete(String key) {
            values.remove(key);
        }
    }

    private interface Action<T> {
        T run(Messenger messenger) throws Exception;
    }

    private static final class Phone {
        final Memory memory = new Memory();
        final String number;

        Phone(String number) {
            this.number = number;
        }

        /** A new Messenger every time, as after a process restart. */
        <T> T call(Action<T> action) throws Exception {
            Map<String, byte[]> before = new HashMap<>(memory.values);
            try {
                return action.run(new Messenger(memory));
            } catch (Exception e) {
                memory.values = before;
                throw e;
            }
        }
    }

    private static final class Pair {
        final Phone alice = new Phone(ALICE_NUMBER);
        final Phone bob = new Phone(BOB_NUMBER);
        final String bobId;
        final String aliceId;

        Pair() throws Exception {
            byte[] invite = alice.call(m -> m.createInvite(alice.number));
            Messenger.Accepted accepted = bob.call(m -> m.acceptInvite(invite, bob.number));
            aliceId = accepted.peer.id;
            check("bob learns alice's number", accepted.peer.number.equals(ALICE_NUMBER));
            Messenger.Peer peer = alice.call(m -> m.finishPairing(accepted.answer));
            bobId = peer.id;
            check("alice learns bob's number", peer.number.equals(BOB_NUMBER));
        }

        Pair confirmed() throws Exception {
            String sms = alice.call(m -> m.confirmation(bobId));
            check("confirmation", bob.call(m -> m.decrypt(aliceId, sms)).kind
                    == Messenger.Incoming.Kind.CONFIRMATION);
            return this;
        }

        String fromAlice(String text) throws Exception {
            return alice.call(m -> m.encryptText(bobId, text));
        }

        String fromBob(String text) throws Exception {
            return bob.call(m -> m.encryptText(aliceId, text));
        }

        Messenger.Incoming toAlice(String sms) throws Exception {
            return alice.call(m -> m.decrypt(bobId, sms));
        }

        Messenger.Incoming toBob(String sms) throws Exception {
            return bob.call(m -> m.decrypt(aliceId, sms));
        }
    }

    private static void smsText() {
        Random random = new Random(1);
        for (int size = 0; size < 300; size++) {
            byte[] data = new byte[size];
            random.nextBytes(data);
            String text = SmsText.encode(data);
            check("base85 round trip " + size, Arrays.equals(data, SmsText.decode(text)));
            check("GSM characters", text.matches("[!-Z_a-z]*"));
        }
        check("126 bytes fit in one SMS", SmsText.encode(new byte[126]).length() <= 160);
        check("243 bytes fit in two SMS", SmsText.encode(new byte[243]).length() <= 306);
        for (String bad : new String[] {"", "%", "hello", "%1a", "%1ab cd", "%1zzzzz", "%1{{{{{", "%1ąąąąą"}) {
            check("rejects " + bad, SmsText.decode(bad) == null);
        }
    }

    private static void qrFrames() {
        Random random = new Random(2);
        for (int size : new int[] {1, 2, 299, 300, 301, 1810, 4800}) {
            byte[] payload = new byte[size];
            random.nextBytes(payload);
            List<String> frames = new ArrayList<>(QrFrames.split(payload));
            Collections.shuffle(frames, random);
            QrFrames.Collector collector = new QrFrames.Collector();
            check("ignores other codes", collector.add("https://example.com") == null);
            byte[] result = null;
            for (String frame : frames) {
                check("complete too early", result == null);
                result = collector.add(frame);
                if (result == null) {
                    check("repeated frame", collector.add(frame) == null);
                }
            }
            check("payload of " + size, Arrays.equals(payload, result));
        }
        QrFrames.Collector collector = new QrFrames.Collector();
        List<String> old = QrFrames.split(new byte[900]);
        byte[] other = new byte[900];
        other[0] = 1;
        collector.add(old.get(0));
        collector.add(old.get(1));
        List<String> current = QrFrames.split(other);
        check("codes of two payloads are not mixed", collector.add(current.get(2)) == null
                && collector.received() == 1);
    }

    /** Reads a real invite from simulated camera pictures; a single picture is allowed to fail. */
    private static void qrCodesSurviveCamera() throws Exception {
        byte[] invite = new Phone(ALICE_NUMBER).call(m -> m.createInvite(ALICE_NUMBER));
        List<String> frames = QrFrames.split(invite);
        QrFrames.Collector collector = new QrFrames.Collector();
        Random random = new Random(3);
        byte[] result = null;
        int pictures = 0;
        for (String frame : frames) {
            BitMatrix code = new QRCodeWriter().encode(frame, BarcodeFormat.QR_CODE, 0, 0);
            String text = null;
            for (int attempt = 0; attempt < 8 && text == null; attempt++) {
                pictures++;
                text = new QrReader().read(photograph(code, random), PICTURE, PICTURE);
            }
            check("camera reads the code", frame.equals(text));
            result = collector.add(text);
        }
        check("invite read from the codes", Arrays.equals(invite, result));
        System.out.println(frames.size() + " QR codes read from " + pictures + " pictures");
    }

    /** Rotates, blurs and unevenly lights the code, and adds noise. */
    private static byte[] photograph(BitMatrix code, Random random) {
        int size = PICTURE;
        double scale = 600.0 / code.getWidth();
        double angle = Math.toRadians(random.nextInt(21) - 10);
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        double shift = random.nextDouble() - size / 2.0;
        byte[] image = new byte[size * size];
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                double sum = 0;
                for (int s = 0; s < 9; s++) {
                    double dx = x + shift + s % 3 - 1;
                    double dy = y + shift + s / 3 - 1;
                    int u = (int) Math.floor((dx * cos + dy * sin) / scale + code.getWidth() / 2.0);
                    int v = (int) Math.floor((dy * cos - dx * sin) / scale + code.getHeight() / 2.0);
                    boolean dark = u >= 0 && v >= 0 && u < code.getWidth() && v < code.getHeight()
                            && code.get(u, v);
                    sum += dark ? 45 : 190;
                }
                double light = 0.75 + 0.4 * x / size;
                image[y * size + x] = (byte) Math.max(0,
                        Math.min(255, sum / 9 * light + random.nextGaussian() * 10));
            }
        }
        return image;
    }

    private static void pairing() throws Exception {
        Pair pair = new Pair();
        try {
            pair.fromBob("too early");
            check("bob can write before the confirmation", false);
        } catch (NotPairedException e) {
            checks++;
        }
        pair.confirmed();
        check("bob can write", pair.toAlice(pair.fromBob("cześć")).text.equals("cześć"));

        Phone alice = new Phone(ALICE_NUMBER);
        byte[] first = alice.call(m -> m.createInvite(alice.number));
        Messenger.Accepted late = new Phone(BOB_NUMBER).call(m -> m.acceptInvite(first, BOB_NUMBER));
        alice.call(m -> m.createInvite(alice.number));
        expectPairingError("answer to a replaced invite", () -> alice.call(m -> m.finishPairing(late.answer)));

        byte[] invite = alice.call(m -> m.createInvite(alice.number));
        expectPairingError("own invite", () -> alice.call(m -> m.acceptInvite(invite, alice.number)));
        Messenger.Accepted bob = new Phone(BOB_NUMBER).call(m -> m.acceptInvite(invite, BOB_NUMBER));
        Messenger.Accepted eve = new Phone("+48999").call(m -> m.acceptInvite(invite, "+48999"));
        alice.call(m -> m.finishPairing(bob.answer));
        expectPairingError("second answer to one invite", () -> alice.call(m -> m.finishPairing(eve.answer)));
        check("used one-time keys are deleted", alice.memory.values.keySet().stream()
                .noneMatch(key -> key.matches("(prekey|signed|kyber)/.*|invite")));
    }

    private static void conversation() throws Exception {
        Pair pair = new Pair().confirmed();
        String[] texts = {"", "a", "Spotkanie o 18:00?", "zażółć gęślą jaźń", "👩‍👩‍👧 🔒", repeat("x", 1000)};
        for (int round = 0; round < 30; round++) {
            for (String text : texts) {
                check("alice to bob", pair.toBob(pair.fromAlice(text)).text.equals(text));
                check("bob to alice", pair.toAlice(pair.fromBob(text)).text.equals(text));
            }
        }
        check("same text, different SMS", !pair.fromAlice("x").equals(pair.fromAlice("x")));
        byte[] invite = new byte[140];
        new Random(7).nextBytes(invite);
        String call = pair.alice.call(m -> m.encryptCall(pair.bobId, invite));
        Messenger.Incoming incoming = pair.toBob(call);
        check("call", incoming.kind == Messenger.Incoming.Kind.CALL && Arrays.equals(invite, incoming.call));
        check("repeated call SMS does not ring again",
                pair.toBob(call).kind == Messenger.Incoming.Kind.DUPLICATE);
        check("limit", Messenger.fits(repeat("ą", 500)) && !Messenger.fits(repeat("ą", 501)));
    }

    private static void lostReorderedAndRepeated() throws Exception {
        Pair pair = new Pair().confirmed();
        Random random = new Random(4);
        for (int round = 0; round < 40; round++) {
            Map<String, String> sent = new HashMap<>();
            for (int i = 0; i < 6; i++) {
                String text = round + "/" + i;
                sent.put(round % 2 == 0 ? pair.fromAlice(text) : pair.fromBob(text), text);
            }
            List<String> arriving = new ArrayList<>(sent.keySet());
            Collections.shuffle(arriving, random);
            arriving.remove(0);
            for (String sms : arriving) {
                Messenger.Incoming in = round % 2 == 0 ? pair.toBob(sms) : pair.toAlice(sms);
                check("reordered", sent.get(sms).equals(in.text));
                in = round % 2 == 0 ? pair.toBob(sms) : pair.toAlice(sms);
                check("repeated", in.kind == Messenger.Incoming.Kind.DUPLICATE);
            }
        }
    }

    private static void rejectsForgeries() throws Exception {
        Pair pair = new Pair().confirmed();
        String sms = pair.fromAlice("przelej 100 zł");
        for (int i = 2; i < sms.length(); i += 7) {
            char changed = sms.charAt(i) == '5' ? '6' : '5';
            String forged = sms.substring(0, i) + changed + sms.substring(i + 1);
            check("changed character " + i, unreadable(pair.toBob(forged)));
        }
        check("shortened", unreadable(pair.toBob(sms.substring(0, sms.length() - 5))));
        check("own message sent back", unreadable(pair.toAlice(sms)));
        check("message from another pair", unreadable(pair.toBob(new Pair().confirmed().fromAlice("x"))));
        check("unknown sender", unreadable(new Phone("+48111").call(m -> m.decrypt(pair.aliceId, sms))));
        check("the original still opens", pair.toBob(sms).text.equals("przelej 100 zł"));

        Phone alice = new Phone(ALICE_NUMBER);
        byte[] invite = alice.call(m -> m.createInvite(alice.number));
        for (int i : new int[] {0, 9, 80, 110, 150, 900, 1750}) {
            byte[] forged = invite.clone();
            forged[i] ^= 4;
            try {
                Messenger.Accepted accepted =
                        new Phone(BOB_NUMBER).call(m -> m.acceptInvite(forged, BOB_NUMBER));
                expectPairingError("invite changed at " + i,
                        () -> alice.call(m -> m.finishPairing(accepted.answer)));
            } catch (PairingException e) {
                checks++;
            }
        }
        Phone bob = new Phone(BOB_NUMBER);
        Messenger.Accepted accepted = bob.call(m -> m.acceptInvite(invite, BOB_NUMBER));
        String bobId = ProtocolStore.address(
                new ProtocolStore(bob.memory).getIdentityKeyPair().getPublicKey()).getName();
        int accepts = 0;
        for (int i = 0; i < accepted.answer.length; i++) {
            byte[] forged = accepted.answer.clone();
            forged[i] ^= 1;
            Map<String, byte[]> before = new HashMap<>(alice.memory.values);
            try {
                // libsignal does not authenticate the registration id and the version nibble.
                Messenger.Peer peer = alice.call(m -> m.finishPairing(forged));
                check("answer changed at " + i, peer.number.equals(BOB_NUMBER) && peer.id.equals(bobId));
                accepts++;
            } catch (PairingException e) {
                checks++;
            }
            alice.memory.values = before;
        }
        check("nearly every change is rejected", accepts <= 6);
        check("the original answer still works",
                alice.call(m -> m.finishPairing(accepted.answer)).number.equals(BOB_NUMBER));
    }

    private static void malformedInput() throws Exception {
        Pair pair = new Pair().confirmed();
        Random random = new Random(5);
        for (int i = 0; i < 3000; i++) {
            byte[] data = new byte[random.nextInt(200)];
            random.nextBytes(data);
            if (data.length > 0 && i % 2 == 0) {
                data[0] = 0x44;
            }
            check("random SMS", unreadable(pair.toBob(SmsText.encode(data))));
            data = Arrays.copyOf(data, i % 3 == 0 ? data.length : 1900);
            if (data.length > 0) {
                data[0] = (byte) (1 + i % 2);
            }
            byte[] code = data;
            expectPairingError("random invite", () -> pair.bob.call(m -> m.acceptInvite(code, BOB_NUMBER)));
            expectPairingError("random answer", () -> pair.alice.call(m -> m.finishPairing(code)));
        }
        check("still working", pair.toBob(pair.fromAlice("ok")).text.equals("ok"));
    }

    private static void crashBeforeCommit() throws Exception {
        Pair pair = new Pair().confirmed();
        String sms = pair.fromAlice("first");
        Map<String, byte[]> before = new HashMap<>(pair.bob.memory.values);
        pair.toBob(sms);
        pair.bob.memory.values = before;
        check("message opens again after a rollback", pair.toBob(sms).text.equals("first"));
        check("conversation goes on", pair.toAlice(pair.fromBob("second")).text.equals("second"));
    }

    private static void pairingAgain() throws Exception {
        Pair pair = new Pair().confirmed();
        String old = pair.fromAlice("old");
        byte[] invite = pair.bob.call(m -> m.createInvite(BOB_NUMBER));
        Messenger.Accepted accepted = pair.alice.call(m -> m.acceptInvite(invite, ALICE_NUMBER));
        check("same people, same ids", accepted.peer.id.equals(pair.bobId)
                && pair.bob.call(m -> m.finishPairing(accepted.answer)).id.equals(pair.aliceId));
        check("message of the old session", unreadable(pair.toBob(old)));
        String confirmation = pair.bob.call(m -> m.confirmation(pair.aliceId));
        pair.toAlice(confirmation);
        check("new session works", pair.toBob(pair.fromAlice("new")).text.equals("new"));
        pair.alice.call(m -> {
            m.forget(pair.bobId);
            return null;
        });
        try {
            pair.fromAlice("gone");
            check("wrote to a deleted contact", false);
        } catch (NotPairedException e) {
            checks++;
        }
    }

    private static void smsCount() throws Exception {
        Random random = new Random(6);
        for (int length = 0; length <= 330; length += 10) {
            Pair pair = new Pair().confirmed();
            String text = repeat("x", length);
            int highest = 0;
            for (int i = 0; i < 100; i++) {
                boolean fromAlice = random.nextInt(3) > 0;
                String sms = fromAlice ? pair.fromAlice(text) : pair.fromBob(text);
                check("delivered", text.equals((fromAlice ? pair.toBob(sms) : pair.toAlice(sms)).text));
                highest = Math.max(highest, sms.length() <= 160 ? 1 : (sms.length() + 152) / 153);
            }
            check(length + " characters: " + highest + " SMS, promised at most "
                    + Messenger.maxSmsCount(text), highest <= Messenger.maxSmsCount(text));
        }
    }

    private static void history() throws Exception {
        History.Created created = History.create("trudne hasło 1".toCharArray());
        byte[] text = "tajne".getBytes("UTF-8");
        byte[] sealed = created.history.seal("message/1", text);
        byte[] incoming = History.sealIncoming(created.publicKey, "message/1", text);

        History opened = History.open(created.wrapped, "trudne hasło 1".toCharArray());
        check("history opens", Arrays.equals(text, opened.open("message/1", sealed)));
        check("message received while locked", Arrays.equals(text, opened.openIncoming("message/1", incoming)));
        check("wrong password", History.open(created.wrapped, "trudne hasło 2".toCharArray()) == null);
        check("sealed twice looks different", !Arrays.equals(sealed, opened.seal("message/1", text))
                && !Arrays.equals(incoming, History.sealIncoming(created.publicKey, "message/1", text)));
        expectLocked("another conversation", () -> opened.open("message/2", sealed));
        expectLocked("another conversation", () -> opened.openIncoming("message/2", incoming));
        for (int i = 0; i < incoming.length; i += 5) {
            byte[] forged = incoming.clone();
            forged[i] ^= 1;
            expectLocked("forged message", () -> opened.openIncoming("message/1", forged));
        }
        for (int i = 4; i < created.wrapped.length; i += 9) {
            byte[] forged = created.wrapped.clone();
            forged[i] ^= 1;
            check("forged key file", History.open(forged, "trudne hasło 1".toCharArray()) == null);
        }

        byte[] again = opened.wrap("nowe hasło 22".toCharArray());
        check("changed password", Arrays.equals(text,
                History.open(again, "nowe hasło 22".toCharArray()).open("message/1", sealed)));
        check("old password no longer fits", History.open(again, "trudne hasło 1".toCharArray()) == null);
        opened.destroy();
        expectLocked("after locking", () -> opened.open("message/1", sealed));
        expectLocked("after locking", () -> opened.openIncoming("message/1", incoming));
    }

    private static void expectLocked(String what, Failing action) throws Exception {
        try {
            action.run();
        } catch (java.security.GeneralSecurityException e) {
            checks++;
            return;
        }
        check(what + " could be read", false);
    }

    private static void attempts() {
        Memory values = new Memory();
        long now = 1_000_000;
        for (int i = 0; i < 4; i++) {
            Attempts.failed(values, now);
            check("four attempts are free", Attempts.remaining(values, now) == 0);
        }
        Attempts.failed(values, now);
        check("then half a minute", Attempts.remaining(values, now) == 30_000);
        check("the wait ends", Attempts.remaining(values, now + 30_000) == 0);
        check("a restart begins the wait again", Attempts.remaining(values, 1000) == 30_000);
        check("which then runs as usual", Attempts.remaining(values, 21_000) == 10_000);
        check("and ends", Attempts.remaining(values, 31_000) == 0);
        Attempts.failed(values, now);
        check("then a minute", Attempts.remaining(values, now) == 60_000);
        for (int i = 0; i < 2000; i++) {
            Attempts.failed(values, now);
        }
        check("an hour at most", Attempts.remaining(values, now) == 3_600_000);
        Attempts.succeeded(values);
        check("starts again", Attempts.remaining(values, now) == 0);
    }

    private interface Failing {
        void run() throws Exception;
    }

    private static void expectPairingError(String what, Failing action) throws Exception {
        try {
            action.run();
        } catch (PairingException e) {
            checks++;
            return;
        }
        check(what + " was accepted", false);
    }

    private static boolean unreadable(Messenger.Incoming in) {
        return in.kind == Messenger.Incoming.Kind.UNREADABLE && in.text == null;
    }

    private static String repeat(String text, int count) {
        return String.join("", Collections.nCopies(count, text));
    }

    private static void check(String what, boolean ok) {
        if (!ok) {
            throw new AssertionError(what);
        }
        checks++;
    }
}

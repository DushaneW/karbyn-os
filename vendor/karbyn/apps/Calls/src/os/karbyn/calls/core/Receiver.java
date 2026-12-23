package os.karbyn.calls.core;

import java.util.Arrays;
import java.util.Map;
import java.util.WeakHashMap;

/** Turns the packets of all other people into one audio signal. For one playback thread. */
public final class Receiver {
    /** Decodes one packet; returns null when it cannot. */
    public interface Decoder {
        short[] decode(byte[] packet);

        void close();
    }

    public interface DecoderFactory {
        Decoder create();
    }

    private static final class Voice {
        final Decoder decoder;
        final Concealer concealer;

        Voice(Decoder decoder, int frameSamples) {
            this.decoder = decoder;
            concealer = new Concealer(frameSamples);
        }
    }

    private final CallSession session;
    private final DecoderFactory decoders;
    private final Map<CallSession.Stream, Voice> voices = new WeakHashMap<>();
    private final int[] sum;
    private final short[] frame;

    public Receiver(CallSession session, DecoderFactory decoders, int frameSamples) {
        this.session = session;
        this.decoders = decoders;
        sum = new int[frameSamples];
        frame = new short[frameSamples];
    }

    /** Fills the next frame; silence when nobody is there. */
    public void next(short[] out) {
        Arrays.fill(sum, 0);
        for (CallSession.Stream stream : session.streams()) {
            Voice voice = voices.get(stream);
            if (voice == null) {
                voice = new Voice(decoders.create(), out.length);
                voices.put(stream, voice);
            }
            short[] pcm = stream.buffer.next() == JitterBuffer.Result.FRAME
                    ? voice.decoder.decode(stream.buffer.frame()) : null;
            if (pcm != null && pcm.length == frame.length) {
                voice.concealer.good(pcm);
            } else {
                pcm = frame;
                voice.concealer.fill(pcm);
            }
            for (int i = 0; i < sum.length; i++) {
                sum[i] += pcm[i];
            }
        }
        for (int i = 0; i < out.length; i++) {
            out[i] = (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, sum[i]));
        }
    }

    public void close() {
        for (Voice voice : voices.values()) {
            voice.decoder.close();
        }
        voices.clear();
    }
}

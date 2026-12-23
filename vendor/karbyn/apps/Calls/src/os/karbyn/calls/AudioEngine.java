package os.karbyn.calls;

import android.os.Process;
import android.util.Log;

import java.io.IOException;
import java.util.Arrays;

import os.karbyn.calls.core.CallSession;
import os.karbyn.calls.core.Receiver;
import os.karbyn.calls.core.VoiceChanger;

/** Moves audio between the phone and a call. */
final class AudioEngine {
    private static final String TAG = "KarbynCalls";

    private final CallSession session;
    private final VoiceChanger voice;
    private final Runnable onError;
    private final Thread capture = new Thread(this::capture, "call-capture");
    private final Thread playback = new Thread(this::play, "call-playback");
    private volatile boolean running = true;
    private volatile boolean muted;

    AudioEngine(CallSession session, VoiceChanger voice, Runnable onError) {
        this.session = session;
        this.voice = voice;
        this.onError = onError;
    }

    void start() {
        capture.start();
        playback.start();
    }

    /** Silence is sent on, so nobody on the way can see that the microphone is off. */
    void setMuted(boolean muted) {
        this.muted = muted;
    }

    boolean isMuted() {
        return muted;
    }

    void stop() {
        running = false;
    }

    private void capture() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO);
        Microphone microphone = null;
        Opus.Encoder encoder = null;
        try {
            microphone = new Microphone();
            encoder = new Opus.Encoder();
            short[] pcm = new short[Audio.FRAME_SAMPLES];
            while (running && microphone.read(pcm)) {
                if (muted) {
                    Arrays.fill(pcm, (short) 0);
                }
                voice.process(pcm);
                encoder.encode(pcm, session::sendAudio);
            }
        } catch (IOException | IllegalStateException e) {
            Log.e(TAG, "recording failed", e);
            onError.run();
        } finally {
            if (microphone != null) {
                microphone.close();
            }
            if (encoder != null) {
                encoder.close();
            }
        }
    }

    private void play() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO);
        Receiver receiver = new Receiver(session, AudioEngine::decoder, Audio.FRAME_SAMPLES);
        Speaker speaker = new Speaker();
        short[] pcm = new short[Audio.FRAME_SAMPLES];
        while (running) {
            receiver.next(pcm);
            if (!speaker.write(pcm)) {
                break;
            }
        }
        speaker.close();
        receiver.close();
    }

    private static Receiver.Decoder decoder() {
        try {
            return new Opus.Decoder();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}

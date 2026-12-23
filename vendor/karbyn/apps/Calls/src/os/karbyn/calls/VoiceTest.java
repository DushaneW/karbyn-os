package os.karbyn.calls;

import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import os.karbyn.calls.core.VoiceChanger;

/** Records a few seconds and plays them back changed. The recording exists in memory only. */
final class VoiceTest {
    enum Step { RECORDING, PLAYING, DONE, FAILED }

    private static final int FRAMES = 4 * 50;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Consumer<Step> listener;
    private volatile boolean cancelled;

    private VoiceTest(Consumer<Step> listener) {
        this.listener = listener;
    }

    /** The listener runs on the main thread. */
    static VoiceTest start(VoiceChanger.Mode mode, Consumer<Step> listener) {
        VoiceTest test = new VoiceTest(listener);
        new Thread(() -> test.run(mode), "voice-test").start();
        return test;
    }

    void cancel() {
        cancelled = true;
    }

    private void run(VoiceChanger.Mode mode) {
        List<short[]> frames = new ArrayList<>();
        tell(Step.RECORDING);
        try {
            record(frames);
            if (cancelled) {
                return;
            }
            tell(Step.PLAYING);
            play(frames, mode);
            tell(Step.DONE);
        } catch (IllegalStateException e) {
            tell(Step.FAILED);
        }
    }

    private void record(List<short[]> frames) {
        Microphone microphone = new Microphone();
        try {
            while (frames.size() < FRAMES && !cancelled) {
                short[] frame = new short[Audio.FRAME_SAMPLES];
                if (!microphone.read(frame)) {
                    throw new IllegalStateException("no sound");
                }
                frames.add(frame);
            }
        } finally {
            microphone.close();
        }
    }

    private void play(List<short[]> frames, VoiceChanger.Mode mode) {
        VoiceChanger voice = new VoiceChanger(Audio.SAMPLE_RATE);
        voice.setMode(mode);
        Speaker speaker = Speaker.forMedia();
        try {
            for (short[] frame : frames) {
                if (cancelled) {
                    return;
                }
                voice.process(frame);
                speaker.write(frame);
            }
        } finally {
            speaker.close();
        }
    }

    private void tell(Step step) {
        main.post(() -> {
            if (!cancelled) {
                listener.accept(step);
            }
        });
    }
}

package os.karbyn.calls;

/** 20 ms of 48 kHz mono at a time, the native format of Opus. */
final class Audio {
    static final int SAMPLE_RATE = 48000;
    static final int FRAME_SAMPLES = SAMPLE_RATE / 50;
    static final int FRAME_MICROS = 20000;

    private Audio() {}
}

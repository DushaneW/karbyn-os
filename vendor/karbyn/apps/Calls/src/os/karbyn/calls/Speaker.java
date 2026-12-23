package os.karbyn.calls;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;

final class Speaker {
    private final AudioTrack track;

    /** For calls. */
    Speaker() {
        this(AudioAttributes.USAGE_VOICE_COMMUNICATION);
    }

    /** Through the loudspeaker, like music. */
    static Speaker forMedia() {
        return new Speaker(AudioAttributes.USAGE_MEDIA);
    }

    private Speaker(int usage) {
        AudioFormat format = new AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(Audio.SAMPLE_RATE)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build();
        int minimum = AudioTrack.getMinBufferSize(Audio.SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
        track = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(usage)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build())
                .setAudioFormat(format)
                .setBufferSizeInBytes(Math.max(minimum, 2 * 2 * Audio.FRAME_SAMPLES))
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .build();
        track.play();
    }

    /** Waits until there is room, which sets the pace of the playback thread. */
    boolean write(short[] pcm) {
        return track.write(pcm, 0, pcm.length) == pcm.length;
    }

    void close() {
        track.release();
    }
}

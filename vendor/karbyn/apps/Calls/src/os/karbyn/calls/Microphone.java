package os.karbyn.calls;

import android.annotation.SuppressLint;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.media.audiofx.AcousticEchoCanceler;
import android.media.audiofx.NoiseSuppressor;

/** The phone's microphone with its echo cancellation. */
final class Microphone {
    private final AudioRecord record;

    /** CallActivity starts the call only with the microphone permission. */
    @SuppressLint("MissingPermission")
    Microphone() {
        int minimum = AudioRecord.getMinBufferSize(Audio.SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        record = new AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, Audio.SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                Math.max(minimum, 4 * 2 * Audio.FRAME_SAMPLES));
        if (record.getState() != AudioRecord.STATE_INITIALIZED) {
            throw new IllegalStateException("no microphone");
        }
        int session = record.getAudioSessionId();
        if (AcousticEchoCanceler.isAvailable()) {
            AcousticEchoCanceler echo = AcousticEchoCanceler.create(session);
            if (echo != null) {
                echo.setEnabled(true);
            }
        }
        if (NoiseSuppressor.isAvailable()) {
            NoiseSuppressor noise = NoiseSuppressor.create(session);
            if (noise != null) {
                noise.setEnabled(true);
            }
        }
        record.startRecording();
    }

    /** Waits for the next frame. */
    boolean read(short[] pcm) {
        int size = 0;
        while (size < pcm.length) {
            int read = record.read(pcm, size, pcm.length - size);
            if (read <= 0) {
                return false;
            }
            size += read;
        }
        return true;
    }

    void close() {
        record.release();
    }
}

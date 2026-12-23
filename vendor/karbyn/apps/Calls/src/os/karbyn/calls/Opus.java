package os.karbyn.calls;

import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.util.Log;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.function.BiConsumer;

import os.karbyn.calls.core.Receiver;

/** Opus through Android's codecs, which parse data from the network in a sandboxed process. */
final class Opus {
    private static final String TAG = "KarbynCalls";
    private static final int BIT_RATE = 24000;
    private static final long WAIT_MICROS = 10000;

    private Opus() {}

    static final class Encoder {
        private final MediaCodec codec;
        private final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        private final byte[] packet = new byte[2 * Audio.FRAME_SAMPLES];
        private long time;

        Encoder() throws IOException {
            MediaFormat format = MediaFormat.createAudioFormat(
                    MediaFormat.MIMETYPE_AUDIO_OPUS, Audio.SAMPLE_RATE, 1);
            format.setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE);
            format.setInteger(MediaFormat.KEY_BITRATE_MODE,
                    MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR);
            format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 2 * Audio.FRAME_SAMPLES);
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_OPUS);
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            codec.start();
        }

        void encode(short[] pcm, BiConsumer<byte[], Integer> output) {
            int input = codec.dequeueInputBuffer(WAIT_MICROS);
            if (input >= 0) {
                ByteBuffer buffer = codec.getInputBuffer(input);
                buffer.order(ByteOrder.nativeOrder()).asShortBuffer().put(pcm);
                codec.queueInputBuffer(input, 0, 2 * pcm.length, time, 0);
            }
            time += Audio.FRAME_MICROS;
            int index;
            while ((index = codec.dequeueOutputBuffer(info, 0)) != MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (index < 0) {
                    continue;
                }
                boolean audio = (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0;
                if (audio && info.size > 0 && info.size <= packet.length) {
                    ByteBuffer buffer = codec.getOutputBuffer(index);
                    buffer.position(info.offset);
                    buffer.get(packet, 0, info.size);
                    output.accept(packet, info.size);
                }
                codec.releaseOutputBuffer(index, false);
            }
        }

        void close() {
            codec.release();
        }
    }

    static final class Decoder implements Receiver.Decoder {
        private final MediaCodec codec;
        private final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        private long time;

        Decoder() throws IOException {
            MediaFormat format = MediaFormat.createAudioFormat(
                    MediaFormat.MIMETYPE_AUDIO_OPUS, Audio.SAMPLE_RATE, 1);
            format.setByteBuffer("csd-0", ByteBuffer.wrap(head()));
            format.setByteBuffer("csd-1", nanos(0));
            format.setByteBuffer("csd-2", nanos(0));
            codec = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_AUDIO_OPUS);
            codec.configure(format, null, null, 0);
            codec.start();
        }

        @Override
        public short[] decode(byte[] data) {
            try {
                int input = codec.dequeueInputBuffer(WAIT_MICROS);
                if (input < 0) {
                    return null;
                }
                codec.getInputBuffer(input).put(data);
                codec.queueInputBuffer(input, 0, data.length, time, 0);
                time += Audio.FRAME_MICROS;
                int index;
                while ((index = codec.dequeueOutputBuffer(info, WAIT_MICROS))
                        != MediaCodec.INFO_TRY_AGAIN_LATER) {
                    if (index < 0) {
                        continue;
                    }
                    short[] pcm = new short[info.size / 2];
                    ByteBuffer buffer = codec.getOutputBuffer(index);
                    buffer.position(info.offset);
                    buffer.order(ByteOrder.nativeOrder()).asShortBuffer().get(pcm);
                    codec.releaseOutputBuffer(index, false);
                    if (pcm.length > 0) {
                        return pcm;
                    }
                }
            } catch (IllegalStateException e) {
                Log.w(TAG, "decoder failed: " + e.getClass().getSimpleName());
            }
            return null;
        }

        @Override
        public void close() {
            codec.release();
        }

        /** The identification header of an Ogg Opus file: one channel, no pre-skip. */
        private static byte[] head() {
            return ByteBuffer.allocate(19).order(ByteOrder.LITTLE_ENDIAN)
                    .put(new byte[] {'O', 'p', 'u', 's', 'H', 'e', 'a', 'd', 1, 1})
                    .putShort((short) 0).putInt(Audio.SAMPLE_RATE).putShort((short) 0)
                    .put((byte) 0).array();
        }

        private static ByteBuffer nanos(long value) {
            ByteBuffer buffer = ByteBuffer.allocate(8).order(ByteOrder.nativeOrder()).putLong(value);
            buffer.flip();
            return buffer;
        }
    }
}

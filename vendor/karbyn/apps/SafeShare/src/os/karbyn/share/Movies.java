package os.karbyn.share;

import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.net.Uri;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;

import os.karbyn.share.clean.Mp4;

/**
 * Copies sound and pictures of a video into a new file without compressing them again. Other
 * tracks are left out: some cameras store the route in one.
 */
final class Movies {
    private static final int BUFFER_BYTES = 8 << 20;

    private Movies() {}

    static void clean(Context context, Uri source, boolean webm, File target) throws IOException {
        MediaExtractor in = new MediaExtractor();
        MediaMuxer out = null;
        try {
            in.setDataSource(context, source, null);
            out = new MediaMuxer(target.getPath(), webm ? MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM
                    : MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int[] tracks = new int[in.getTrackCount()];
            boolean any = false;
            for (int i = 0; i < tracks.length; i++) {
                MediaFormat format = in.getTrackFormat(i);
                String type = String.valueOf(format.getString(MediaFormat.KEY_MIME));
                if (type.startsWith("video/") || type.startsWith("audio/")) {
                    tracks[i] = out.addTrack(format);
                    in.selectTrack(i);
                    any = true;
                    if (type.startsWith("video/") && format.containsKey(MediaFormat.KEY_ROTATION)) {
                        out.setOrientationHint(format.getInteger(MediaFormat.KEY_ROTATION));
                    }
                }
            }
            if (!any) {
                throw new IOException("neither sound nor pictures");
            }
            out.start();
            copySamples(in, out, tracks);
            out.stop();
        } catch (IllegalArgumentException | IllegalStateException e) {
            throw new IOException(e);
        } finally {
            in.release();
            if (out != null) {
                out.release();
            }
        }
        if (!webm) {
            // The new file has dates and a description of its own.
            try (RandomAccessFile file = new RandomAccessFile(target, "rw")) {
                Mp4.clean(file);
            }
        }
    }

    private static void copySamples(MediaExtractor in, MediaMuxer out, int[] tracks) {
        ByteBuffer buffer = ByteBuffer.allocateDirect(BUFFER_BYTES);
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        for (int size = in.readSampleData(buffer, 0); size >= 0;
                size = in.readSampleData(buffer, 0)) {
            boolean key = (in.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_SYNC) != 0;
            info.set(0, size, in.getSampleTime(), key ? MediaCodec.BUFFER_FLAG_KEY_FRAME : 0);
            out.writeSampleData(tracks[in.getSampleTrackIndex()], buffer, info);
            in.advance();
        }
    }
}

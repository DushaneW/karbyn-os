package os.karbyn.share.clean;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.CRC32;

/** Copies PNG and WebP pictures, keeping only the chunks that are needed to show them. */
public final class Chunks {
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n'};
    private static final Set<String> PNG_KEPT = new HashSet<>(Arrays.asList(
            "IHDR", "PLTE", "IDAT", "IEND", "tRNS", "cHRM", "gAMA", "iCCP", "sBIT", "sRGB", "cICP",
            "bKGD", "pHYs", "acTL", "fcTL", "fdAT"));
    private static final Set<String> WEBP_KEPT = new HashSet<>(Arrays.asList(
            "VP8 ", "VP8L", "VP8X", "ALPH", "ANIM", "ANMF", "ICCP"));
    // The header says that these exist.
    private static final int WEBP_EXIF = 0x08;
    private static final int WEBP_XMP = 0x04;

    private Chunks() {}

    public static boolean isPng(byte[] file) {
        return file.length > PNG.length && Arrays.equals(Arrays.copyOf(file, PNG.length), PNG);
    }

    public static boolean isWebp(byte[] file) {
        return file.length > 12 && name(file, 0).equals("RIFF") && name(file, 8).equals("WEBP");
    }

    public static void cleanPng(byte[] file, OutputStream out) throws IOException {
        if (!isPng(file)) {
            throw new DamagedFileException("no PNG");
        }
        out.write(PNG);
        ByteBuffer in = ByteBuffer.wrap(file);
        int position = PNG.length;
        while (position + 12 <= file.length) {
            long length = 12 + (in.getInt(position) & 0xffffffffL);
            if (position + length > file.length) {
                break;
            }
            String name = name(file, position + 4);
            if (PNG_KEPT.contains(name)) {
                out.write(file, position, (int) length);
            } else if (name.equals("eXIf")) {
                byte[] orientation = Orientation.only(file, position + 8, position + (int) length - 4);
                if (orientation != null) {
                    writePngChunk(name, orientation, out);
                }
            }
            if (name.equals("IEND")) {
                return;
            }
            position += (int) length;
        }
        throw new DamagedFileException("no end");
    }

    public static void cleanWebp(byte[] file, OutputStream out) throws IOException {
        if (!isWebp(file)) {
            throw new DamagedFileException("no WebP");
        }
        ByteBuffer in = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN);
        long end = 8 + (in.getInt(4) & 0xffffffffL);
        if (end > file.length) {
            throw new DamagedFileException("too short");
        }
        ByteArrayOutputStream kept = new ByteArrayOutputStream(file.length);
        int flags = -1;
        byte[] orientation = null;
        int position = 12;
        while (position + 8 <= end) {
            long size = in.getInt(position + 4) & 0xffffffffL;
            // Chunks start at even positions.
            long length = 8 + size + (size & 1);
            if (position + 8 + size > end) {
                throw new DamagedFileException("chunk too long");
            }
            length = Math.min(length, end - position);
            String name = name(file, position);
            if (WEBP_KEPT.contains(name)) {
                if (name.equals("VP8X") && size > 0 && flags < 0) {
                    flags = kept.size() + 8;
                }
                kept.write(file, position, (int) length);
            } else if (name.equals("EXIF") && flags >= 0) {
                // Some writers put the name from JPEG files in front.
                int start = position + 8 + (file.length > position + 12
                        && name(file, position + 8).equals("Exif") ? 6 : 0);
                orientation = Orientation.only(file, start, position + 8 + (int) size);
            }
            position += (int) length;
        }
        if (orientation != null) {
            kept.write(ByteBuffer.allocate(8 + orientation.length).order(ByteOrder.LITTLE_ENDIAN)
                    .put("EXIF".getBytes(StandardCharsets.US_ASCII))
                    .putInt(orientation.length).put(orientation).array());
        }
        byte[] chunks = kept.toByteArray();
        if (flags >= 0) {
            chunks[flags] &= ~(WEBP_XMP | WEBP_EXIF);
            chunks[flags] |= orientation == null ? 0 : WEBP_EXIF;
        }
        out.write(ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
                .put(file, 0, 4).putInt(4 + chunks.length).put(file, 8, 4).array());
        out.write(chunks);
    }

    private static void writePngChunk(String name, byte[] content, OutputStream out)
            throws IOException {
        byte[] named = ByteBuffer.allocate(4 + content.length)
                .put(name.getBytes(StandardCharsets.US_ASCII)).put(content).array();
        CRC32 sum = new CRC32();
        sum.update(named);
        out.write(ByteBuffer.allocate(4).putInt(content.length).array());
        out.write(named);
        out.write(ByteBuffer.allocate(4).putInt((int) sum.getValue()).array());
    }

    private static String name(byte[] file, int position) {
        return new String(file, position, 4, StandardCharsets.ISO_8859_1);
    }
}

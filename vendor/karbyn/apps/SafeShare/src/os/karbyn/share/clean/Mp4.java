package os.karbyn.share.clean;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Overwrites the metadata of an MP4 file in place: descriptions, location and all dates. Nothing
 * moves, so the tables that point to sound and pictures stay right.
 */
public final class Mp4 {
    private static final Set<String> CONTAINERS = new HashSet<>(Arrays.asList(
            "moov", "trak", "mdia", "minf", "edts", "dinf", "mvex", "moof", "traf"));
    private static final Set<String> METADATA = new HashSet<>(Arrays.asList(
            "udta", "meta", "uuid", "Xtra", "free", "skip", "wide"));
    private static final Set<String> DATED = new HashSet<>(Arrays.asList("mvhd", "tkhd", "mdhd"));

    private Mp4() {}

    public static void clean(RandomAccessFile file) throws IOException {
        clean(file, 0, file.length());
    }

    private static void clean(RandomAccessFile file, long start, long end) throws IOException {
        long position = start;
        while (position < end) {
            if (position + 8 > end) {
                throw new DamagedFileException("box too short");
            }
            file.seek(position);
            long size = file.readInt() & 0xffffffffL;
            byte[] name = new byte[4];
            file.readFully(name);
            int header = 8;
            if (size == 1) {
                size = file.readLong();
                header = 16;
            } else if (size == 0) {
                size = end - position;
            }
            if (size < header || size > end - position) {
                throw new DamagedFileException("box too long");
            }
            String type = new String(name, StandardCharsets.ISO_8859_1);
            if (METADATA.contains(type)) {
                file.seek(position + 4);
                file.write("free".getBytes(StandardCharsets.ISO_8859_1));
                erase(file, position + header, size - header);
            } else if (DATED.contains(type)) {
                file.seek(position + header);
                // Version 1 has 64-bit dates. Both follow the version and flags.
                int dates = file.readByte() == 1 ? 16 : 8;
                if (size < header + 4 + dates) {
                    throw new DamagedFileException("no dates");
                }
                erase(file, position + header + 4, dates);
            } else if (CONTAINERS.contains(type)) {
                clean(file, position + header, position + size);
            }
            position += size;
        }
    }

    private static void erase(RandomAccessFile file, long position, long length) throws IOException {
        byte[] zeros = new byte[8192];
        file.seek(position);
        for (long left = length; left > 0; left -= zeros.length) {
            file.write(zeros, 0, (int) Math.min(left, zeros.length));
        }
    }
}

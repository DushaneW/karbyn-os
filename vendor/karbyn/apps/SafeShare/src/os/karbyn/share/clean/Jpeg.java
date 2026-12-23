package os.karbyn.share.clean;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Copies a JPEG without its metadata. The picture itself is not compressed again.
 *
 * <p>Kept are the picture, its colour profile and its orientation. Everything behind the end of the
 * picture is dropped too: phones hide videos and unedited versions there.
 */
public final class Jpeg {
    private static final int MARKER = 0xff;
    private static final int START = 0xd8;
    private static final int END = 0xd9;
    private static final int SCAN = 0xda;
    private static final int COMMENT = 0xfe;
    private static final byte[] JFIF = ascii("JFIF\0");
    private static final byte[] EXIF = ascii("Exif\0\0");
    private static final byte[] PROFILE = ascii("ICC_PROFILE\0");
    private static final byte[] ADOBE = ascii("Adobe");

    private Jpeg() {}

    public static boolean matches(byte[] file) {
        return file.length > 3 && at(file, 0) == MARKER && at(file, 1) == START && at(file, 2) == MARKER;
    }

    public static void clean(byte[] file, OutputStream out) throws IOException {
        if (!matches(file)) {
            throw new DamagedFileException("no JPEG");
        }
        out.write(file, 0, 2);
        int position = 2;
        while (true) {
            if (at(file, position) != MARKER) {
                throw new DamagedFileException("marker expected");
            }
            while (at(file, position + 1) == MARKER) {
                position++;
            }
            int marker = at(file, position + 1);
            if (marker == END) {
                out.write(file, position, 2);
                return;
            }
            if (isAlone(marker)) {
                out.write(file, position, 2);
                position += 2;
                continue;
            }
            int length = 2 + (at(file, position + 2) << 8 | at(file, position + 3));
            if (length < 4 || position + length > file.length) {
                throw new DamagedFileException("segment too long");
            }
            copySegment(file, position, length, marker, out);
            position += length;
            if (marker == SCAN) {
                int end = endOfScan(file, position);
                out.write(file, position, end - position);
                position = end;
            }
        }
    }

    private static void copySegment(byte[] file, int position, int length, int marker,
            OutputStream out) throws IOException {
        int content = position + 4;
        boolean application = marker >= 0xe0 && marker <= 0xef;
        if (!application && marker != COMMENT) {
            out.write(file, position, length);
        } else if (marker == 0xe0 && startsWith(file, content, JFIF) && length >= 18) {
            // Without the thumbnail, which can still show what was cut off the picture.
            out.write(new byte[] {(byte) MARKER, (byte) 0xe0, 0, 16});
            out.write(file, content, 12);
            out.write(new byte[2]);
        } else if (marker == 0xe1 && startsWith(file, content, EXIF)) {
            byte[] orientation = Orientation.only(file, content + EXIF.length, position + length);
            if (orientation != null) {
                out.write(new byte[] {(byte) MARKER, (byte) 0xe1, 0,
                        (byte) (2 + EXIF.length + orientation.length)});
                out.write(EXIF);
                out.write(orientation);
            }
        } else if (marker == 0xe2 && startsWith(file, content, PROFILE)
                || marker == 0xee && startsWith(file, content, ADOBE)) {
            out.write(file, position, length);
        }
    }

    /** Inside a scan a marker byte is followed by zero or by a restart marker. */
    private static int endOfScan(byte[] file, int position) throws IOException {
        for (int i = position; i + 1 < file.length; i++) {
            if (at(file, i) == MARKER) {
                int next = at(file, i + 1);
                if (next != 0 && next != MARKER && !(next >= 0xd0 && next <= 0xd7)) {
                    return i;
                }
            }
        }
        throw new DamagedFileException("no end");
    }

    private static boolean isAlone(int marker) {
        return marker == 0x01 || marker >= 0xd0 && marker <= 0xd7;
    }

    private static boolean startsWith(byte[] file, int position, byte[] prefix) {
        for (int i = 0; i < prefix.length; i++) {
            if (position + i >= file.length || file[position + i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    /** Minus one behind the end, which no comparison accepts. */
    private static int at(byte[] file, int position) {
        return position < file.length ? file[position] & 0xff : -1;
    }

    private static byte[] ascii(String text) {
        return text.getBytes(StandardCharsets.US_ASCII);
    }
}

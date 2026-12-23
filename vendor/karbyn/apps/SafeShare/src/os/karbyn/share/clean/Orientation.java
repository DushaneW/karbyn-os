package os.karbyn.share.clean;

/** How a picture has to be turned. The only entry of the Exif metadata worth keeping. */
final class Orientation {
    private static final int UPRIGHT = 1;
    private static final int LAST = 8;

    private Orientation() {}

    /**
     * Reads the first directory of a TIFF header between start and end.
     *
     * @return a header with nothing but the orientation, or null for upright pictures
     */
    static byte[] only(byte[] file, int start, int end) {
        int orientation = read(file, start, end);
        return orientation <= UPRIGHT || orientation > LAST ? null
                : new byte[] {'M', 'M', 0, 42, 0, 0, 0, 8, 0, 1,
                        0x01, 0x12, 0, 3, 0, 0, 0, 1, 0, (byte) orientation, 0, 0, 0, 0, 0, 0};
    }

    private static int read(byte[] file, int start, int end) {
        if (end - start < 14) {
            return UPRIGHT;
        }
        boolean little = file[start] == 'I';
        long directory = start + number(file, start + 4, 4, little);
        if (directory + 2 > end) {
            return UPRIGHT;
        }
        int entries = (int) number(file, (int) directory, 2, little);
        for (int i = 0; i < entries; i++) {
            long entry = directory + 2 + 12L * i;
            if (entry + 12 > end) {
                return UPRIGHT;
            }
            if (number(file, (int) entry, 2, little) == 0x0112) {
                return (int) number(file, (int) entry + 8, 2, little);
            }
        }
        return UPRIGHT;
    }

    private static long number(byte[] file, int position, int bytes, boolean little) {
        long value = 0;
        for (int i = 0; i < bytes; i++) {
            value = value << 8 | file[position + (little ? bytes - 1 - i : i)] & 0xff;
        }
        return value;
    }
}

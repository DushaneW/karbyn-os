package os.karbyn.share.clean;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Iterator;
import java.util.Random;
import java.util.zip.CRC32;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;

public final class CleanTest {
    private static final String SECRET = "SECRET-52.2297N-21.0122E";
    private static int checks;

    private interface Step {
        void run() throws IOException;
    }

    public static void main(String[] arguments) throws Exception {
        for (boolean progressive : new boolean[] {false, true}) {
            jpeg(progressive);
        }
        png();
        webp();
        mp4();
        System.out.println(checks + " checks passed");
    }

    private static void jpeg(boolean progressive) throws Exception {
        byte[] plain = encodeJpeg(picture(), progressive);
        ByteArrayOutputStream file = new ByteArrayOutputStream();
        file.write(plain, 0, 2);
        file.write(segment(0xe1, join("Exif\0\0".getBytes(), exif(6))));
        file.write(segment(0xe1, ("http://ns.adobe.com/xap/1.0/\0" + SECRET).getBytes()));
        file.write(segment(0xe2, ("MPF\0" + SECRET).getBytes()));
        file.write(segment(0xe2, "ICC_PROFILE\0\1\1profile".getBytes()));
        file.write(segment(0xed, ("Photoshop 3.0\0" + SECRET).getBytes()));
        file.write(segment(0xe5, SECRET.getBytes()));
        file.write(segment(0xfe, SECRET.getBytes()));
        file.write(plain, 2, plain.length - 2);
        file.write(SECRET.getBytes());
        file.write(plain);

        byte[] clean = jpeg(file.toByteArray());
        check("nothing left in the JPEG", !contains(clean, "SECRET") && !contains(clean, "Pixel"));
        check("profile kept", contains(clean, "ICC_PROFILE"));
        check("orientation kept", contains(clean, new String(new byte[] {1, 0x12, 0, 3, 0, 0, 0, 1, 0, 6},
                StandardCharsets.ISO_8859_1)));
        byte[] viewable = jpeg(insert(plain, segment(0xfe, SECRET.getBytes())));
        check("picture unchanged", same(decode(plain), decode(viewable)));
        check("cleaning twice changes nothing", Arrays.equals(clean, jpeg(clean)));
        check("upright pictures need no Exif", !contains(jpeg(insert(plain,
                segment(0xe1, join("Exif\0\0".getBytes(), exif(1))))), "Exif"));

        byte[] thumbnail = "JFIF\0\1\2\0\0\1\0\1\1\1RGB".getBytes(StandardCharsets.ISO_8859_1);
        check("thumbnail dropped", !contains(jpeg(insert(plain, segment(0xe0, thumbnail))), "RGB"));
        for (int length = 0; length < plain.length; length += 97) {
            byte[] cut = Arrays.copyOf(plain, length);
            expectDamaged("cut JPEG", () -> Jpeg.clean(cut, new ByteArrayOutputStream()));
        }
        noise(file.toByteArray(), data -> Jpeg.clean(data, new ByteArrayOutputStream()));
    }

    private static void png() throws Exception {
        ByteArrayOutputStream encoded = new ByteArrayOutputStream();
        ImageIO.write(picture(), "png", encoded);
        byte[] plain = encoded.toByteArray();
        ByteArrayOutputStream file = new ByteArrayOutputStream();
        file.write(plain, 0, 33);
        for (String name : new String[] {"tEXt", "zTXt", "iTXt", "eXIf", "tIME", "prIv"}) {
            file.write(pngChunk(name, SECRET.getBytes()));
        }
        file.write(plain, 33, plain.length - 33);
        file.write(SECRET.getBytes());
        ByteArrayOutputStream clean = new ByteArrayOutputStream();
        Chunks.cleanPng(file.toByteArray(), clean);
        check("nothing left in the PNG", !contains(clean.toByteArray(), "SECRET"));
        check("PNG picture unchanged", same(decode(plain), decode(clean.toByteArray())));
        ByteArrayOutputStream turned = new ByteArrayOutputStream();
        Chunks.cleanPng(join(Arrays.copyOf(plain, 33), pngChunk("eXIf", exif(3)),
                Arrays.copyOfRange(plain, 33, plain.length)), turned);
        check("orientation of a PNG kept", Arrays.equals(turned.toByteArray(),
                join(Arrays.copyOf(plain, 33), pngChunk("eXIf", Orientation.only(exif(3), 0, 200)),
                        Arrays.copyOfRange(plain, 33, plain.length))));
        for (int length = 0; length < plain.length; length += 53) {
            byte[] cut = Arrays.copyOf(plain, length);
            expectDamaged("cut PNG", () -> Chunks.cleanPng(cut, new ByteArrayOutputStream()));
        }
        noise(file.toByteArray(), data -> Chunks.cleanPng(data, new ByteArrayOutputStream()));
    }

    private static void webp() throws Exception {
        byte[] header = {0x3c, 0, 0, 0, 9, 0, 0, 9, 0, 0};
        byte[] file = riff(webpChunk("VP8X", header), webpChunk("ICCP", "profile".getBytes()),
                webpChunk("VP8 ", new byte[] {1, 2, 3}), webpChunk("EXIF", SECRET.getBytes()),
                webpChunk("XMP ", SECRET.getBytes()), webpChunk("abcd", SECRET.getBytes()));
        ByteArrayOutputStream clean = new ByteArrayOutputStream();
        Chunks.cleanWebp(join(file, SECRET.getBytes()), clean);
        byte[] cleanHeader = header.clone();
        cleanHeader[0] = 0x30;
        check("WebP keeps only the picture", Arrays.equals(clean.toByteArray(), riff(
                webpChunk("VP8X", cleanHeader), webpChunk("ICCP", "profile".getBytes()),
                webpChunk("VP8 ", new byte[] {1, 2, 3}))));
        for (String prefix : new String[] {"", "Exif\0\0"}) {
            ByteArrayOutputStream turned = new ByteArrayOutputStream();
            Chunks.cleanWebp(riff(webpChunk("VP8X", header), webpChunk("VP8 ", new byte[] {1, 2}),
                    webpChunk("EXIF", join(prefix.getBytes(), exif(8)))), turned);
            check("orientation of a WebP kept", Arrays.equals(turned.toByteArray(), riff(
                    webpChunk("VP8X", new byte[] {0x38, 0, 0, 0, 9, 0, 0, 9, 0, 0}),
                    webpChunk("VP8 ", new byte[] {1, 2}),
                    webpChunk("EXIF", Orientation.only(exif(8), 0, 200)))));
        }
        noise(file, data -> Chunks.cleanWebp(data, new ByteArrayOutputStream()));
    }

    private static void mp4() throws Exception {
        byte[] dates = {1, 2, 3, 4, 5, 6, 7, 8};
        byte[] mvhd = box("mvhd", new byte[4], dates, "rest".getBytes());
        byte[] mdhd = box("mdhd", new byte[] {1, 0, 0, 0}, dates, dates, "rest".getBytes());
        byte[] track = box("trak", box("tkhd", new byte[4], dates, "rest".getBytes()),
                box("mdia", mdhd, box("minf", box("stbl", "tables".getBytes()))),
                box("udta", SECRET.getBytes()));
        byte[] movie = join(box("ftyp", "isom".getBytes()), box("uuid", SECRET.getBytes()),
                box("mdat", "sound and pictures".getBytes()),
                box("moov", mvhd, track, box("udta", box("\u00a9xyz", SECRET.getBytes())),
                        box("meta", SECRET.getBytes())));
        byte[] clean = mp4(movie);
        check("nothing left in the MP4", !contains(clean, "SECRET") && !contains(clean, "xyz")
                && !contains(clean, new String(dates, StandardCharsets.ISO_8859_1)));
        check("MP4 keeps its length", clean.length == movie.length);
        for (String kept : new String[] {"sound and pictures", "tables", "rest", "isom"}) {
            check("MP4 keeps " + kept, indexOf(clean, kept) == indexOf(movie, kept));
        }
        expectDamaged("cut MP4", () -> mp4(Arrays.copyOf(movie, movie.length - 3)));
        noise(movie, CleanTest::mp4);
    }

    private interface Cleaner {
        void clean(byte[] data) throws IOException;
    }

    /** Damaged files from strangers may be refused but must not crash or hang. */
    private static void noise(byte[] file, Cleaner cleaner) {
        Random random = new Random(7);
        for (int i = 0; i < 300; i++) {
            byte[] damaged = file.clone();
            for (int j = 0; j < 1 + i % 5; j++) {
                damaged[random.nextInt(damaged.length)] = (byte) random.nextInt();
            }
            try {
                cleaner.clean(damaged);
            } catch (IOException e) {
                // Refused.
            }
            checks++;
        }
    }

    private static byte[] jpeg(byte[] file) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Jpeg.clean(file, out);
        return out.toByteArray();
    }

    private static byte[] mp4(byte[] data) throws IOException {
        File file = File.createTempFile("clean", ".mp4");
        try {
            Files.write(file.toPath(), data);
            try (RandomAccessFile access = new RandomAccessFile(file, "rw")) {
                Mp4.clean(access);
            }
            return Files.readAllBytes(file.toPath());
        } finally {
            file.delete();
        }
    }

    private static BufferedImage picture() {
        BufferedImage image = new BufferedImage(160, 120, BufferedImage.TYPE_INT_RGB);
        Random random = new Random(3);
        for (int y = 0; y < 120; y++) {
            for (int x = 0; x < 160; x++) {
                image.setRGB(x, y, x * 90000 + y * 500 + random.nextInt(40));
            }
        }
        return image;
    }

    private static byte[] encodeJpeg(BufferedImage image, boolean progressive) throws IOException {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
        ImageWriter writer = writers.next();
        ImageWriteParam options = writer.getDefaultWriteParam();
        if (progressive) {
            options.setProgressiveMode(ImageWriteParam.MODE_DEFAULT);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writer.setOutput(ImageIO.createImageOutputStream(out));
        writer.write(null, new IIOImage(image, null, null), options);
        ((javax.imageio.stream.ImageOutputStream) writer.getOutput()).flush();
        writer.dispose();
        return out.toByteArray();
    }

    /** Camera model and orientation, little endian like many phones. */
    private static byte[] exif(int orientation) {
        ByteBuffer out = ByteBuffer.allocate(200).order(ByteOrder.LITTLE_ENDIAN);
        out.put("II".getBytes()).putShort((short) 42).putInt(8).putShort((short) 2);
        out.putShort((short) 0x0110).putShort((short) 2).putInt(8).putInt(100);
        out.putShort((short) 0x0112).putShort((short) 3).putInt(1).putShort((short) orientation);
        out.position(100);
        out.put(("Pixel 9\0" + SECRET).getBytes());
        return out.array();
    }

    private static byte[] segment(int marker, byte[] content) {
        return join(new byte[] {(byte) 0xff, (byte) marker, (byte) (content.length + 2 >> 8),
                (byte) (content.length + 2)}, content);
    }

    private static byte[] insert(byte[] jpeg, byte[] segment) {
        return join(Arrays.copyOf(jpeg, 2), segment, Arrays.copyOfRange(jpeg, 2, jpeg.length));
    }

    private static byte[] pngChunk(String name, byte[] content) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        CRC32 crc = new CRC32();
        crc.update(join(name.getBytes(), content));
        out.writeInt(content.length);
        out.write(name.getBytes());
        out.write(content);
        out.writeInt((int) crc.getValue());
        return bytes.toByteArray();
    }

    private static byte[] webpChunk(String name, byte[] content) {
        return join(name.getBytes(), ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(content.length).array(), content, new byte[content.length & 1]);
    }

    private static byte[] riff(byte[]... chunks) {
        byte[] content = join("WEBP".getBytes(), join(chunks));
        return join("RIFF".getBytes(), ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(content.length).array(), content);
    }

    private static byte[] box(String name, byte[]... content) {
        byte[] all = join(content);
        return join(ByteBuffer.allocate(4).putInt(8 + all.length).array(),
                name.getBytes(StandardCharsets.ISO_8859_1), all);
    }

    private static byte[] join(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) {
            out.write(part, 0, part.length);
        }
        return out.toByteArray();
    }

    private static BufferedImage decode(byte[] file) throws IOException {
        return ImageIO.read(new ByteArrayInputStream(file));
    }

    private static boolean same(BufferedImage a, BufferedImage b) {
        int width = a.getWidth();
        int height = a.getHeight();
        return width == b.getWidth() && height == b.getHeight() && Arrays.equals(
                a.getRGB(0, 0, width, height, null, 0, width),
                b.getRGB(0, 0, width, height, null, 0, width));
    }

    private static boolean contains(byte[] data, String text) {
        return indexOf(data, text) >= 0;
    }

    private static int indexOf(byte[] data, String text) {
        return new String(data, StandardCharsets.ISO_8859_1).indexOf(text);
    }

    private static void expectDamaged(String what, Step step) {
        try {
            step.run();
        } catch (IOException e) {
            checks++;
            return;
        }
        check(what + " was accepted", false);
    }

    private static void check(String what, boolean good) {
        if (!good) {
            throw new AssertionError(what);
        }
        checks++;
    }
}

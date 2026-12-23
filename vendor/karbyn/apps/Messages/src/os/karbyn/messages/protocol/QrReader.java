package os.karbyn.messages.protocol;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.ReaderException;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;

/** Finds a QR code in the brightness plane of a camera picture. */
public final class QrReader {
    private final QRCodeReader reader = new QRCodeReader();

    /** Returns null when no code can be read. */
    public String read(byte[] luminance, int width, int height) {
        String text = decode(luminance, width, height);
        // The binarizer mistakes noise for detail in large modules; averaging removes the noise.
        return text != null ? text : decode(halve(luminance, width, height), width / 2, height / 2);
    }

    private String decode(byte[] luminance, int width, int height) {
        try {
            return reader.decode(new BinaryBitmap(new HybridBinarizer(new PlanarYUVLuminanceSource(
                    luminance, width, height, 0, 0, width, height, false)))).getText();
        } catch (ReaderException e) {
            return null;
        }
    }

    private static byte[] halve(byte[] in, int width, int height) {
        int halfWidth = width / 2;
        int halfHeight = height / 2;
        byte[] out = new byte[halfWidth * halfHeight];
        for (int y = 0; y < halfHeight; y++) {
            for (int x = 0; x < halfWidth; x++) {
                int i = 2 * y * width + 2 * x;
                out[y * halfWidth + x] = (byte) (((in[i] & 0xff) + (in[i + 1] & 0xff)
                        + (in[i + width] & 0xff) + (in[i + width + 1] & 0xff)) / 4);
            }
        }
        return out;
    }
}

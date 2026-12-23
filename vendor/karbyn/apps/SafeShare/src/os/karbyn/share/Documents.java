package os.karbyn.share;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.graphics.pdf.PdfDocument;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/**
 * Turns every page of a PDF into a picture. Author, comments, covered text, scripts and older
 * versions cannot survive that.
 */
final class Documents {
    private static final float DOTS_PER_POINT = 150f / 72;
    private static final int MAX_PIXELS = 3000;

    private Documents() {}

    static void clean(File source, File target) throws IOException {
        PdfDocument out = new PdfDocument();
        try (PdfRenderer in = new PdfRenderer(
                ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY))) {
            for (int i = 0; i < in.getPageCount(); i++) {
                try (PdfRenderer.Page page = in.openPage(i)) {
                    copy(page, out, i + 1);
                }
            }
            try (FileOutputStream stream = new FileOutputStream(target)) {
                out.writeTo(stream);
            }
        } catch (SecurityException e) {
            throw new IOException("needs a password", e);
        } finally {
            out.close();
        }
    }

    private static void copy(PdfRenderer.Page page, PdfDocument out, int number) {
        int width = page.getWidth();
        int height = page.getHeight();
        float scale = Math.min(DOTS_PER_POINT, (float) MAX_PIXELS / Math.max(width, height));
        Bitmap picture = Bitmap.createBitmap(Math.max(1, Math.round(width * scale)),
                Math.max(1, Math.round(height * scale)), Bitmap.Config.ARGB_8888);
        picture.eraseColor(Color.WHITE);
        Matrix matrix = new Matrix();
        matrix.setScale(scale, scale);
        page.render(picture, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_PRINT);
        PdfDocument.Page copy = out.startPage(
                new PdfDocument.PageInfo.Builder(width, height, number).create());
        copy.getCanvas().drawBitmap(picture, null, new Rect(0, 0, width, height), null);
        out.finishPage(copy);
        picture.recycle();
    }
}

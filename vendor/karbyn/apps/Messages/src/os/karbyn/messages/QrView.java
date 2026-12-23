package os.karbyn.messages;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

import java.util.ArrayList;
import java.util.List;

import os.karbyn.messages.protocol.QrFrames;

/** Shows a payload as a loop of QR codes. The bar below them shows which part it is. */
public final class QrView extends View {
    private static final long FRAME_MILLIS = 300;

    private static final float BAR = 0.06f;

    private final Paint paint = new Paint();
    private final List<BitMatrix> codes = new ArrayList<>();
    private final Runnable next = this::showNext;
    private int current;

    public QrView(Context context, AttributeSet attributes) {
        super(context, attributes);
        paint.setColor(Color.BLACK);
        setBackgroundColor(Color.WHITE);
    }

    int parts() {
        return codes.size();
    }

    void show(byte[] payload) {
        codes.clear();
        current = 0;
        try {
            for (String frame : QrFrames.split(payload)) {
                codes.add(new QRCodeWriter().encode(frame, BarcodeFormat.QR_CODE, 0, 0));
            }
        } catch (WriterException e) {
            throw new IllegalStateException(e);
        }
        invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        postDelayed(next, FRAME_MILLIS);
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(next);
        super.onDetachedFromWindow();
    }

    private void showNext() {
        if (!codes.isEmpty()) {
            current = (current + 1) % codes.size();
            invalidate();
        }
        postDelayed(next, FRAME_MILLIS);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        setMeasuredDimension(width, Math.round(width * (1 + BAR)));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (codes.isEmpty()) {
            return;
        }
        drawBar(canvas);
        BitMatrix code = codes.get(current);
        int size = code.getWidth();
        // Whole pixels per module, so that no seams appear between them.
        int module = getWidth() / size;
        int offset = (getWidth() - module * size) / 2;
        paint.setColor(Color.BLACK);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                if (code.get(x, y)) {
                    int left = offset + x * module;
                    int top = offset + y * module;
                    canvas.drawRect(left, top, left + module, top + module, paint);
                }
            }
        }
    }

    private void drawBar(Canvas canvas) {
        float edge = getWidth() * 0.05f;
        float gap = getWidth() * 0.015f;
        float length = (getWidth() - 2 * edge + gap) / codes.size();
        float top = getWidth() * 0.985f;
        float height = getWidth() * 0.022f;
        for (int i = 0; i < codes.size(); i++) {
            float left = edge + i * length;
            paint.setColor(i == current ? Color.BLACK : Color.LTGRAY);
            canvas.drawRoundRect(left, top, left + length - gap, top + height,
                    height / 2, height / 2, paint);
        }
    }
}

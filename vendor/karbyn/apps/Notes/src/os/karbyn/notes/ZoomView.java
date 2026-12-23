package os.karbyn.notes;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.widget.ImageView;

/** Shows a picture that can be enlarged with two fingers or two taps, and moved. */
public final class ZoomView extends ImageView {
    private static final float MAX_ZOOM = 8;
    private static final float TAP_ZOOM = 3;

    private final Matrix fit = new Matrix();
    private final Matrix matrix = new Matrix();
    private final ScaleGestureDetector pinch;
    private final GestureDetector gestures;
    private float zoom = 1;

    public ZoomView(Context context, AttributeSet attributes) {
        super(context, attributes);
        setScaleType(ScaleType.MATRIX);
        pinch = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector detector) {
                zoomTo(zoom * detector.getScaleFactor(), detector.getFocusX(), detector.getFocusY());
                return true;
            }
        });
        gestures = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDoubleTap(MotionEvent event) {
                zoomTo(zoom > 1 ? 1 : TAP_ZOOM, event.getX(), event.getY());
                return true;
            }

            @Override
            public boolean onScroll(MotionEvent first, MotionEvent event, float x, float y) {
                matrix.postTranslate(-x, -y);
                keepInside();
                return true;
            }
        });
    }

    @Override
    public void setImageBitmap(Bitmap bitmap) {
        super.setImageBitmap(bitmap);
        fit();
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        fit();
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        pinch.onTouchEvent(event);
        if (!pinch.isInProgress()) {
            gestures.onTouchEvent(event);
        }
        return true;
    }

    private void fit() {
        if (getDrawable() == null || getWidth() == 0) {
            return;
        }
        fit.setRectToRect(picture(), new RectF(0, 0, getWidth(), getHeight()), Matrix.ScaleToFit.CENTER);
        matrix.set(fit);
        zoom = 1;
        setImageMatrix(matrix);
    }

    private void zoomTo(float wanted, float x, float y) {
        float next = Math.max(1, Math.min(MAX_ZOOM, wanted));
        matrix.postScale(next / zoom, next / zoom, x, y);
        zoom = next;
        keepInside();
    }

    /** No gap between picture and edge, unless the picture is smaller than the screen. */
    private void keepInside() {
        if (getDrawable() == null) {
            return;
        }
        RectF place = picture();
        matrix.mapRect(place);
        matrix.postTranslate(correction(place.left, place.right, getWidth()),
                correction(place.top, place.bottom, getHeight()));
        setImageMatrix(matrix);
    }

    private static float correction(float start, float end, int space) {
        if (end - start <= space) {
            return (space - end - start) / 2;
        }
        return start > 0 ? -start : end < space ? space - end : 0;
    }

    private RectF picture() {
        return new RectF(0, 0, getDrawable().getIntrinsicWidth(), getDrawable().getIntrinsicHeight());
    }
}

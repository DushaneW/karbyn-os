package os.karbyn.shield;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

/** A round button that acts only after it was held for a moment. A ring shows the progress. */
public final class HoldButton extends View {
    private static final long HOLD_MILLIS = 1000;
    private static final long NOT_PRESSED = -1;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Drawable icon;
    private final float line;
    private final int accent;
    private final int surface;
    private final int outline;
    private final Runnable fire = this::fire;
    private Runnable action = () -> { };
    private long pressedAt = NOT_PRESSED;

    public HoldButton(Context context, AttributeSet attributes) {
        super(context, attributes);
        icon = context.getDrawable(R.drawable.power);
        line = 6 * getResources().getDisplayMetrics().density;
        accent = context.getColor(R.color.accent);
        surface = context.getColor(R.color.surface);
        outline = context.getColor(R.color.outline);
        setClickable(true);
    }

    void setAction(Runnable action) {
        this.action = action;
    }

    /** Screen readers have no hold gesture of this kind, so a normal activation has to do. */
    @Override
    public boolean performAccessibilityAction(int id, Bundle arguments) {
        if (id == AccessibilityNodeInfo.ACTION_CLICK && isEnabled()) {
            action.run();
            return true;
        }
        return super.performAccessibilityAction(id, arguments);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) {
            return false;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                pressedAt = SystemClock.uptimeMillis();
                postDelayed(fire, HOLD_MILLIS);
                invalidate();
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                release();
                break;
            default:
                break;
        }
        return true;
    }

    @Override
    protected void onDetachedFromWindow() {
        release();
        super.onDetachedFromWindow();
    }

    private void release() {
        removeCallbacks(fire);
        pressedAt = NOT_PRESSED;
        invalidate();
    }

    private void fire() {
        release();
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        action.run();
    }

    /** From the clock and not from an animation: with animations switched off those end at once. */
    private float progress() {
        return pressedAt == NOT_PRESSED ? 0
                : Math.min(1, (SystemClock.uptimeMillis() - pressedAt) / (float) HOLD_MILLIS);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float progress = progress();
        float center = getWidth() / 2f;
        float radius = center - line;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(surface);
        canvas.drawCircle(center, center, radius, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(line / 3);
        paint.setColor(outline);
        canvas.drawCircle(center, center, radius, paint);
        if (progress > 0) {
            paint.setStrokeWidth(line);
            paint.setColor(accent);
            canvas.drawArc(line, line, getWidth() - line, getHeight() - line,
                    -90, 360 * progress, false, paint);
        }
        int half = Math.round(getWidth() * (0.17f + 0.02f * progress));
        icon.setBounds((int) center - half, (int) center - half, (int) center + half, (int) center + half);
        icon.setAlpha(isEnabled() ? 255 : 90);
        icon.draw(canvas);
        if (pressedAt != NOT_PRESSED) {
            postInvalidateOnAnimation();
        }
    }
}

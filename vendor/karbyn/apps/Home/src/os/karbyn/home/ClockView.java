package os.karbyn.home;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.text.format.DateFormat;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

import java.util.Calendar;

/** Hours above minutes, in the line style of the logo. */
public final class ClockView extends View {
    private static final int[] DIGITS = {R.drawable.digit_0, R.drawable.digit_1, R.drawable.digit_2,
            R.drawable.digit_3, R.drawable.digit_4, R.drawable.digit_5, R.drawable.digit_6,
            R.drawable.digit_7, R.drawable.digit_8, R.drawable.digit_9};

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            update();
        }
    };
    private final Drawable[] hourDigits = new Drawable[10];
    private final Drawable[] minuteDigits = new Drawable[10];
    private final int digitHeight;
    private final int digitGap;
    private final int lineGap;
    private String hours = "";
    private String minutes = "";
    private Runnable onUpdate = () -> { };

    public ClockView(Context context, AttributeSet attributes) {
        super(context, attributes);
        TypedValue accent = new TypedValue();
        context.getTheme().resolveAttribute(R.attr.accent, accent, true);
        for (int i = 0; i < 10; i++) {
            hourDigits[i] = context.getDrawable(DIGITS[i]).mutate();
            hourDigits[i].setTint(context.getColor(R.color.text));
            minuteDigits[i] = context.getDrawable(DIGITS[i]).mutate();
            minuteDigits[i].setTint(accent.data);
        }
        digitHeight = hourDigits[0].getIntrinsicHeight();
        digitGap = getResources().getDimensionPixelSize(R.dimen.digit_gap);
        lineGap = getResources().getDimensionPixelSize(R.dimen.line_gap);
        update();
    }

    /** Runs whenever the time or the date changes. */
    void setOnUpdate(Runnable onUpdate) {
        this.onUpdate = onUpdate;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        IntentFilter filter = new IntentFilter(Intent.ACTION_TIME_TICK);
        filter.addAction(Intent.ACTION_TIME_CHANGED);
        filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        getContext().registerReceiver(receiver, filter);
        update();
    }

    @Override
    protected void onDetachedFromWindow() {
        getContext().unregisterReceiver(receiver);
        super.onDetachedFromWindow();
    }

    void update() {
        Calendar now = Calendar.getInstance();
        boolean full = DateFormat.is24HourFormat(getContext());
        int hour = full ? now.get(Calendar.HOUR_OF_DAY) : now.get(Calendar.HOUR);
        hours = twoDigits(!full && hour == 0 ? 12 : hour);
        minutes = twoDigits(now.get(Calendar.MINUTE));
        setContentDescription(DateFormat.getTimeFormat(getContext()).format(now.getTime()));
        requestLayout();
        invalidate();
        onUpdate.run();
    }

    private static String twoDigits(int value) {
        return value < 10 ? "0" + value : Integer.toString(value);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        setMeasuredDimension(Math.max(width(hourDigits, hours), width(minuteDigits, minutes)),
                2 * digitHeight + lineGap);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        draw(canvas, hourDigits, hours, 0);
        draw(canvas, minuteDigits, minutes, digitHeight + lineGap);
    }

    private int width(Drawable[] digits, String text) {
        int width = -digitGap;
        for (int i = 0; i < text.length(); i++) {
            width += digits[text.charAt(i) - '0'].getIntrinsicWidth() + digitGap;
        }
        return width;
    }

    private void draw(Canvas canvas, Drawable[] digits, String text, int top) {
        int left = 0;
        for (int i = 0; i < text.length(); i++) {
            Drawable digit = digits[text.charAt(i) - '0'];
            digit.setBounds(left, top, left + digit.getIntrinsicWidth(), top + digitHeight);
            digit.draw(canvas);
            left += digit.getIntrinsicWidth() + digitGap;
        }
    }
}

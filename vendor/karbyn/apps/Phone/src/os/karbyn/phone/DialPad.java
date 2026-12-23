package os.karbyn.phone;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The twelve keys of a phone. */
public final class DialPad extends GridLayout {
    interface Listener {
        void onKeyDown(char key);

        void onKeyUp();
    }

    private static final String KEYS = "123456789*0#";
    private static final String[] LETTERS =
            {"", "ABC", "DEF", "GHI", "JKL", "MNO", "PQRS", "TUV", "WXYZ", "", "+", ""};

    private Listener listener;
    private Runnable onLongZero;

    public DialPad(Context context, AttributeSet attributes) {
        super(context, attributes);
        setColumnCount(3);
        // Digits run from left to right in every language.
        setLayoutDirection(LAYOUT_DIRECTION_LTR);
        for (int i = 0; i < KEYS.length(); i++) {
            LayoutParams place = new LayoutParams(spec(i / 3, 1f), spec(i % 3, 1f));
            place.width = 0;
            place.height = 0;
            addView(key(KEYS.charAt(i), LETTERS[i]), place);
        }
    }

    void setListener(Listener listener) {
        this.listener = listener;
    }

    void setOnLongZero(Runnable action) {
        onLongZero = action;
    }

    @SuppressLint("ClickableViewAccessibility")
    private View key(char key, String letters) {
        LinearLayout view = new LinearLayout(getContext());
        view.setOrientation(LinearLayout.VERTICAL);
        view.setGravity(Gravity.CENTER);
        view.setBackgroundResource(R.drawable.key);
        view.setContentDescription(String.valueOf(key));
        view.addView(text(String.valueOf(key), 32, R.color.text, "sans-serif-light"));
        view.addView(text(letters, 11, R.color.text_secondary, "sans-serif-medium"));
        // The tone lasts as long as the finger stays.
        view.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                listener.onKeyDown(key);
            } else if (event.getActionMasked() == MotionEvent.ACTION_UP
                    || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                listener.onKeyUp();
            }
            return false;
        });
        view.setOnClickListener(v -> { });
        // Screen readers click without touching.
        view.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override
            public boolean performAccessibilityAction(View host, int action, Bundle arguments) {
                if (action == AccessibilityNodeInfo.ACTION_CLICK) {
                    listener.onKeyDown(key);
                    listener.onKeyUp();
                }
                return super.performAccessibilityAction(host, action, arguments);
            }
        });
        if (key == '0') {
            view.setOnLongClickListener(v -> {
                if (onLongZero == null) {
                    return false;
                }
                onLongZero.run();
                return true;
            });
        }
        return view;
    }

    private TextView text(String text, int size, int color, String font) {
        TextView view = new TextView(getContext());
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(getContext().getColor(color));
        view.setTypeface(Typeface.create(font, Typeface.NORMAL));
        view.setIncludeFontPadding(false);
        view.setGravity(Gravity.CENTER);
        return view;
    }
}

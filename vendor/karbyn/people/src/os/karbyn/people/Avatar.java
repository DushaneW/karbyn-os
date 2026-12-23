package os.karbyn.people;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.view.View;

import java.util.Locale;

/** The first letter of a name on a tile like the ones of the app icons. */
public final class Avatar extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final GradientDrawable tile;
    private final Drawable stranger;
    private String letter;

    public Avatar(Context context, AttributeSet attributes) {
        super(context, attributes);
        tile = (GradientDrawable) context.getDrawable(R.drawable.tile).mutate();
        stranger = context.getDrawable(R.drawable.icon_contacts);
        paint.setColor(context.getColor(R.color.accent));
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** Null for strangers. */
    public void setName(String name) {
        String trimmed = name == null ? "" : name.trim();
        letter = trimmed.isEmpty() || !Character.isLetter(trimmed.codePointAt(0)) ? null
                : trimmed.substring(0, trimmed.offsetByCodePoints(0, 1)).toUpperCase(Locale.getDefault());
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int size = Math.min(getWidth(), getHeight());
        tile.setBounds(0, 0, size, size);
        tile.setCornerRadius(0.34f * size);
        tile.draw(canvas);
        if (letter == null) {
            int edge = size / 4;
            stranger.setBounds(edge, edge, size - edge, size - edge);
            stranger.draw(canvas);
        } else {
            paint.setTextSize(0.42f * size);
            canvas.drawText(letter, size / 2f, size / 2f - (paint.ascent() + paint.descent()) / 2, paint);
        }
    }
}

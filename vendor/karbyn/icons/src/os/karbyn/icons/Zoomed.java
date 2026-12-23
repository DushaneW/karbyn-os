package os.karbyn.icons;

import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableWrapper;

/** Draws a drawable larger than its bounds, around their centre. */
final class Zoomed extends DrawableWrapper {
    private final float factor;

    Zoomed(Drawable drawable, float factor) {
        super(drawable);
        this.factor = factor;
    }

    @Override
    public void draw(Canvas canvas) {
        Rect bounds = getBounds();
        canvas.save();
        canvas.scale(factor, factor, bounds.exactCenterX(), bounds.exactCenterY());
        super.draw(canvas);
        canvas.restore();
    }
}

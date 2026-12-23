package os.karbyn.icons;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewOutlineProvider;

/** An app icon: a glyph on a dark tile, or the app's own icon cut to the same shape. */
public final class IconTile extends View {
    /** How an icon is drawn. */
    public static final class Look {
        final Drawable drawable;
        /** Fills the tile instead of standing on it. */
        final boolean full;

        Look(Drawable drawable, boolean full) {
            this.drawable = drawable;
            this.full = full;
        }
    }

    private static final float CORNER = 0.34f;
    private static final float GLYPH = 0.52f;
    private static final float DOT_DP = 5.5f;
    private static final float DOT_RING_DP = 2.5f;

    private final Path shape = new Path();
    private final GradientDrawable tile;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int accent;
    private final float density;
    private final boolean bare;
    private Look look;
    private boolean dot;

    public IconTile(Context context, AttributeSet attributes) {
        this(context, attributes, false);
    }

    /** Bare tiles show only the glyph, for the dock. */
    public IconTile(Context context, boolean bare) {
        this(context, null, bare);
    }

    private IconTile(Context context, AttributeSet attributes, boolean bare) {
        super(context, attributes);
        this.bare = bare;
        TypedValue color = new TypedValue();
        context.getTheme().resolveAttribute(R.attr.accent, color, true);
        accent = color.data;
        density = getResources().getDisplayMetrics().density;
        tile = (GradientDrawable) context.getDrawable(R.drawable.tile).mutate();
        if (!bare) {
            setElevation(6 * density);
            setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(),
                            CORNER * view.getWidth());
                    outline.setAlpha(0.6f);
                }
            });
        }
    }

    public void setLook(Look look) {
        this.look = look;
        invalidate();
    }

    /** Marks an app with a waiting notification. */
    public void setDot(boolean dot) {
        if (dot != this.dot) {
            this.dot = dot;
            invalidate();
        }
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        shape.reset();
        shape.addRoundRect(0, 0, width, height, CORNER * width, CORNER * width, Path.Direction.CW);
        tile.setBounds(0, 0, width, height);
        tile.setCornerRadius(CORNER * width);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (look == null) {
            return;
        }
        drawIcon(canvas);
        if (dot) {
            float edge = (bare ? 0.04f : 0.10f) * getWidth();
            boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
            float x = rtl ? edge : getWidth() - edge;
            paint.setColor(getContext().getColor(R.color.background));
            canvas.drawCircle(x, edge, (DOT_DP + DOT_RING_DP) * density, paint);
            paint.setColor(accent);
            canvas.drawCircle(x, edge, DOT_DP * density, paint);
        }
    }

    private void drawIcon(Canvas canvas) {
        if (look.full) {
            // Adaptive icons draw a mask of their own, so let them bleed over the edge.
            int bleed = bare ? 0 : getWidth() / 12;
            canvas.save();
            canvas.clipPath(shape);
            look.drawable.setBounds(-bleed, -bleed, getWidth() + bleed, getHeight() + bleed);
            look.drawable.draw(canvas);
            canvas.restore();
            return;
        }
        if (!bare) {
            tile.draw(canvas);
        }
        int size = bare ? getWidth() : Math.round(GLYPH * getWidth());
        int offset = (getWidth() - size) / 2;
        look.drawable.setBounds(offset, offset, offset + size, offset + size);
        look.drawable.draw(canvas);
    }
}

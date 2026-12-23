package os.karbyn.home;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Icons in order, in rows of four or side by side in the dock. A gap shows where a dragged icon
 * would land, and the others glide out of its way.
 */
public final class AppGrid extends ViewGroup {
    interface ViewFactory {
        AppView create(App app, boolean dock);
    }

    static final int COLUMNS = 4;
    private static final int NO_GAP = -1;
    private static final long MOVE_MILLIS = 220;

    private final List<App> apps = new ArrayList<>();
    /** Where each icon was drawn last, in the coordinates of the parent. */
    private final Map<View, int[]> places = new HashMap<>();
    private final boolean dock;
    private ViewFactory factory;
    private int gap = NO_GAP;
    private int cellHeight;

    public AppGrid(Context context, AttributeSet attributes) {
        super(context, attributes);
        dock = getId() == R.id.dock;
        setClipChildren(false);
        setClipToPadding(false);
    }

    void setFactory(ViewFactory factory) {
        this.factory = factory;
    }

    List<App> apps() {
        return new ArrayList<>(apps);
    }

    /** Keeps the views of apps that stay, so that they can move to their new places. */
    void show(List<App> wanted, int gap) {
        if (wanted.equals(apps) && gap == this.gap) {
            return;
        }
        Map<App, View> old = new HashMap<>();
        for (int i = 0; i < getChildCount(); i++) {
            old.put(((AppView) getChildAt(i)).app(), getChildAt(i));
        }
        removeAllViews();
        apps.clear();
        apps.addAll(wanted);
        this.gap = gap;
        for (App app : apps) {
            View view = old.remove(app);
            addView(view != null ? view : factory.create(app, dock));
        }
        for (View gone : old.values()) {
            places.remove(gone);
        }
        setVisibility(slots() == 0 ? GONE : VISIBLE);
        requestLayout();
    }

    /** Fresh views for changed icons or names. */
    void reset() {
        removeAllViews();
        places.clear();
        apps.clear();
        gap = NO_GAP;
    }

    int gap() {
        return gap;
    }

    /** The position closest to a point in the coordinates of this view. */
    int slotAt(float x, float y, int slots) {
        int columns = dock ? Math.max(1, slots) : COLUMNS;
        int width = getWidth() - getPaddingLeft() - getPaddingRight();
        float across = (x - getPaddingLeft()) / width;
        int column = (int) Math.floor((isRtl() ? 1 - across : across) * columns);
        column = Math.max(0, Math.min(columns - 1, column));
        int row = dock || cellHeight == 0 ? 0 : Math.max(0, (int) Math.floor(y / cellHeight));
        return Math.min(Math.max(0, slots - 1), row * columns + column);
    }

    private int slots() {
        return apps.size() + (gap == NO_GAP ? 0 : 1);
    }

    private boolean isRtl() {
        return getLayoutDirection() == LAYOUT_DIRECTION_RTL;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        int columns = dock ? Math.max(1, slots()) : COLUMNS;
        int cellWidth = (width - getPaddingLeft() - getPaddingRight()) / columns;
        int childHeight = dock ? MeasureSpec.makeMeasureSpec(
                MeasureSpec.getSize(heightSpec), MeasureSpec.EXACTLY)
                : MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).measure(
                    MeasureSpec.makeMeasureSpec(cellWidth, MeasureSpec.EXACTLY), childHeight);
            cellHeight = getChildAt(i).getMeasuredHeight();
        }
        if (cellHeight == 0) {
            cellHeight = getResources().getDimensionPixelSize(R.dimen.empty_row);
        }
        int rows = (slots() + columns - 1) / columns;
        setMeasuredDimension(width,
                dock ? MeasureSpec.getSize(heightSpec) : rows * cellHeight);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int columns = dock ? Math.max(1, slots()) : COLUMNS;
        int cellWidth = (right - left - getPaddingLeft() - getPaddingRight()) / columns;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            int slot = gap != NO_GAP && i >= gap ? i + 1 : i;
            int column = isRtl() ? columns - 1 - slot % columns : slot % columns;
            int x = getPaddingLeft() + column * cellWidth;
            int y = slot / columns * cellHeight;
            child.layout(x, y, x + child.getMeasuredWidth(), y + child.getMeasuredHeight());
            glide(child, left + x, top + y);
        }
    }

    /** Starts at the old place on the screen, also when the whole grid has moved. */
    private void glide(View child, int x, int y) {
        int[] old = places.put(child, new int[] {x, y});
        if (old == null || old[0] == x && old[1] == y) {
            return;
        }
        child.setTranslationX(child.getTranslationX() + old[0] - x);
        child.setTranslationY(child.getTranslationY() + old[1] - y);
        child.animate().translationX(0).translationY(0).setDuration(MOVE_MILLIS)
                .setInterpolator(new PathInterpolator(0.2f, 0, 0, 1)).start();
    }
}

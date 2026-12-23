package os.karbyn.home;

import android.content.ClipData;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Point;
import android.view.DragEvent;
import android.view.View;
import android.widget.Toast;

import java.util.List;

import os.karbyn.icons.IconTile;

/** Moves an icon between the app list, the home page and the dock. */
final class DragHandler implements View.OnDragListener {
    interface Listener {
        /** Icons were moved, added or removed. */
        void onChanged();
    }

    private static final float SHADOW_SCALE = 1.18f;

    private final Context context;
    private final View root;
    private final AppGrid home;
    private final AppGrid dock;
    private final View removeZone;
    private final Listener listener;

    private App app;
    private List<App> homeBefore;
    private List<App> dockBefore;
    private boolean fromPage;
    private boolean overRemove;

    DragHandler(View root, AppGrid home, AppGrid dock, View removeZone, Listener listener) {
        context = root.getContext();
        this.root = root;
        this.home = home;
        this.dock = dock;
        this.removeZone = removeZone;
        this.listener = listener;
        root.setOnDragListener(this);
    }

    /** Must be called while the finger is still down. */
    void start(AppView view) {
        app = view.app();
        homeBefore = home.apps();
        dockBefore = dock.apps();
        fromPage = view.getParent() == home || view.getParent() == dock;
        AppGrid source = view.getParent() == dock ? dock : view.getParent() == home ? home : null;
        int size = context.getResources().getDimensionPixelSize(R.dimen.tile);
        IconTile picture = new IconTile(context, false);
        picture.setLook(app.look);
        picture.measure(View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY));
        picture.layout(0, 0, size, size);
        if (!root.startDragAndDrop(ClipData.newPlainText(null, null), new Shadow(picture), this,
                View.DRAG_FLAG_OPAQUE)) {
            app = null;
            return;
        }
        if (source != null) {
            List<App> rest = source.apps();
            int index = rest.indexOf(app);
            rest.remove(app);
            source.show(rest, index);
        }
        if (fromPage) {
            removeZone.setVisibility(View.VISIBLE);
            removeZone.setAlpha(0);
            removeZone.animate().alpha(1).setDuration(160).start();
            fadeClock(0.12f);
        }
    }

    @Override
    public boolean onDrag(View view, DragEvent event) {
        if (event.getLocalState() != this || app == null) {
            return false;
        }
        switch (event.getAction()) {
            case DragEvent.ACTION_DRAG_LOCATION:
                follow(event.getX(), event.getY());
                break;
            case DragEvent.ACTION_DRAG_EXITED:
                closeGaps();
                break;
            case DragEvent.ACTION_DROP:
                follow(event.getX(), event.getY());
                return drop();
            case DragEvent.ACTION_DRAG_ENDED:
                if (!event.getResult()) {
                    home.show(homeBefore, -1);
                    dock.show(dockBefore, -1);
                }
                highlightRemove(false);
                removeZone.setVisibility(View.GONE);
                fadeClock(1);
                app = null;
                break;
            default:
                break;
        }
        return true;
    }

    private void follow(float x, float y) {
        int[] rootPlace = place(root);
        int[] removePlace = place(removeZone);
        int[] dockPlace = place(dockArea());
        float screenX = rootPlace[0] + x;
        float screenY = rootPlace[1] + y;
        boolean remove = fromPage && screenY < removePlace[1] + 1.4f * removeZone.getHeight();
        highlightRemove(remove);
        if (remove) {
            closeGaps();
            return;
        }
        // The dock can be empty and invisible, so the lower edge of the page decides.
        AppGrid target = screenY > dockPlace[1] ? dock : home;
        AppGrid other = target == dock ? home : dock;
        List<App> others = other.apps();
        other.show(others, -1);
        List<App> apps = target.apps();
        // An app dragged out of the list may already be on the page: then it moves.
        apps.remove(app);
        if (apps.size() >= limit(target)) {
            target.show(target.apps(), -1);
            return;
        }
        int[] targetPlace = place(target);
        target.show(apps, target.slotAt(screenX - targetPlace[0], screenY - targetPlace[1],
                apps.size() + 1));
    }

    private boolean drop() {
        if (overRemove) {
            listener.onChanged();
            return true;
        }
        AppGrid target = home.gap() >= 0 ? home : dock.gap() >= 0 ? dock : null;
        if (target == null) {
            Toast.makeText(context, R.string.no_room, Toast.LENGTH_SHORT).show();
            return false;
        }
        List<App> apps = target.apps();
        apps.add(target.gap(), app);
        target.show(apps, -1);
        listener.onChanged();
        return true;
    }

    private void closeGaps() {
        home.show(home.apps(), -1);
        dock.show(dock.apps(), -1);
    }

    private void highlightRemove(boolean over) {
        if (over != overRemove) {
            overRemove = over;
            removeZone.setActivated(over);
            float scale = over ? 1.08f : 1;
            removeZone.animate().scaleX(scale).scaleY(scale).setDuration(120).start();
        }
    }

    /** Makes room for the remove zone, which lies over the clock. */
    private void fadeClock(float alpha) {
        root.findViewById(R.id.time).animate().alpha(alpha).setDuration(160).start();
    }

    private View dockArea() {
        return root.findViewById(R.id.dock_area);
    }

    private int limit(AppGrid grid) {
        return grid == dock ? Look.MAX_DOCK : Look.MAX_HOME;
    }

    private static int[] place(View view) {
        int[] place = new int[2];
        view.getLocationInWindow(place);
        return place;
    }

    /** The icon under the finger, a little larger than its place. */
    private static final class Shadow extends View.DragShadowBuilder {
        Shadow(View picture) {
            super(picture);
        }

        @Override
        public void onProvideShadowMetrics(Point size, Point touch) {
            int side = Math.round(SHADOW_SCALE * getView().getWidth());
            size.set(side, side);
            touch.set(side / 2, side * 3 / 5);
        }

        @Override
        public void onDrawShadow(Canvas canvas) {
            canvas.scale(SHADOW_SCALE, SHADOW_SCALE);
            getView().draw(canvas);
        }
    }
}

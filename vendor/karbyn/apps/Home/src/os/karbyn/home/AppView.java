package os.karbyn.home;

import android.annotation.SuppressLint;
import android.content.Context;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.animation.OvershootInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

import os.karbyn.icons.IconTile;

/** Icon with an optional name below. Gives way a little under the finger and can be dragged. */
final class AppView extends LinearLayout {
    interface Actions {
        void onOpen(AppView view);

        /** The finger has rested on the icon and may still start to move. */
        void onHold(AppView view);

        /** The finger moves after holding. */
        void onDrag(AppView view);
    }

    private final int slop;
    private Actions actions;
    private float heldX;
    private float heldY;
    private boolean held;
    private final IconTile tile;
    private final TextView label;
    private App app;

    AppView(Context context, boolean dock) {
        super(context);
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER);
        setClipChildren(false);
        setClipToPadding(false);
        tile = new IconTile(context, dock);
        int size = getResources().getDimensionPixelSize(dock ? R.dimen.dock_icon : R.dimen.tile);
        addView(tile, new LayoutParams(size, size));
        label = new TextView(context);
        label.setTextColor(context.getColor(R.color.text));
        label.setTextSize(12.5f);
        label.setMaxLines(1);
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setGravity(Gravity.CENTER);
        label.setShadowLayer(6, 0, 1, 0x99000000);
        label.setVisibility(dock ? GONE : VISIBLE);
        LayoutParams below = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        below.topMargin = getResources().getDimensionPixelSize(R.dimen.label_gap);
        addView(label, below);
        int padding = getResources().getDimensionPixelSize(R.dimen.app_padding);
        setPadding(padding / 2, padding, padding / 2, padding);
    }

    void show(App app, boolean withLabel) {
        this.app = app;
        tile.setLook(app.look);
        label.setText(app.label);
        label.setVisibility(withLabel ? VISIBLE : GONE);
        setContentDescription(app.label);
        updateDot();
    }

    void setActions(Actions actions) {
        this.actions = actions;
        setOnClickListener(v -> actions.onOpen(this));
        setOnLongClickListener(v -> {
            held = true;
            // From here on the gesture belongs to the icon and scrolls nothing.
            getParent().requestDisallowInterceptTouchEvent(true);
            actions.onHold(this);
            return true;
        });
    }

    void updateDot() {
        boolean dot = Dots.isWaiting(app);
        tile.setDot(dot);
        setStateDescription(dot ? getContext().getString(R.string.new_notification) : null);
    }

    App app() {
        return app;
    }

    IconTile tile() {
        return tile;
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                held = false;
                heldX = event.getX();
                heldY = event.getY();
                tile.animate().scaleX(0.88f).scaleY(0.88f).setDuration(90).start();
                break;
            case MotionEvent.ACTION_MOVE:
                if (held && Math.hypot(event.getX() - heldX, event.getY() - heldY) > slop) {
                    held = false;
                    actions.onDrag(this);
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                tile.animate().scaleX(1).scaleY(1).setDuration(260)
                        .setInterpolator(new OvershootInterpolator(2.2f)).start();
                break;
            default:
                break;
        }
        return super.onTouchEvent(event);
    }
}

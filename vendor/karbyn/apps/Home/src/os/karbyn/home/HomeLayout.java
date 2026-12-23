package os.karbyn.home;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;

/** The home page with the app list behind it. The list follows the finger. */
public final class HomeLayout extends FrameLayout {
    interface Listener {
        /** From 0, home, to 1, app list. */
        void onProgress(float progress);

        void onSettled(boolean open);
    }

    private static final long SETTLE_MILLIS = 340;

    private final int slop;
    private final float flingVelocity;
    private Listener listener;
    private View list;
    private ValueAnimator animator;
    private VelocityTracker velocity;
    private float progress;
    private float downX;
    private float downY;
    private float dragStart;
    private float dragProgress;
    private boolean dragging;

    public HomeLayout(Context context, AttributeSet attributes) {
        super(context, attributes);
        ViewConfiguration configuration = ViewConfiguration.get(context);
        slop = configuration.getScaledTouchSlop();
        flingVelocity = 6f * configuration.getScaledMinimumFlingVelocity();
    }

    /** The list can only be pulled down when it is scrolled to its top. */
    void setUp(Listener listener, View list) {
        this.listener = listener;
        this.list = list;
        apply(0);
    }

    boolean isOpen() {
        return progress > 0.5f;
    }

    void settle(boolean open) {
        if (animator != null) {
            animator.cancel();
        }
        float target = open ? 1 : 0;
        animator = ValueAnimator.ofFloat(progress, target);
        animator.setDuration(Math.max(140, (long) (SETTLE_MILLIS * Math.abs(target - progress))));
        animator.setInterpolator(new PathInterpolator(0.2f, 0, 0, 1));
        animator.addUpdateListener(animation -> apply((float) animation.getAnimatedValue()));
        animator.addListener(new AnimatorListenerAdapter() {
            private boolean canceled;

            @Override
            public void onAnimationCancel(Animator animation) {
                canceled = true;
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                if (!canceled) {
                    listener.onSettled(open);
                }
            }
        });
        animator.start();
    }

    private void apply(float progress) {
        this.progress = progress;
        listener.onProgress(progress);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getX();
                downY = event.getY();
                dragging = false;
                break;
            case MotionEvent.ACTION_MOVE:
                return startsDrag(event);
            default:
                break;
        }
        return false;
    }

    private boolean startsDrag(MotionEvent event) {
        float moved = event.getY() - downY;
        if (Math.abs(moved) < slop || Math.abs(moved) < Math.abs(event.getX() - downX)) {
            return false;
        }
        boolean wanted = isOpen() ? moved > 0 && !list.canScrollVertically(-1) : moved < 0;
        if (wanted) {
            if (animator != null) {
                animator.cancel();
            }
            dragging = true;
            dragStart = event.getY();
            dragProgress = progress;
            velocity = VelocityTracker.obtain();
        }
        return wanted;
    }

    /** Long presses are handled by the click listeners of the activity. */
    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!dragging) {
            if (event.getActionMasked() == MotionEvent.ACTION_MOVE && startsDrag(event)) {
                cancelLongPress();
                setPressed(false);
                return true;
            }
            return super.onTouchEvent(event);
        }
        velocity.addMovement(event);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                float moved = (dragStart - event.getY()) / (0.55f * getHeight());
                apply(Math.max(0, Math.min(1, dragProgress + moved)));
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                velocity.computeCurrentVelocity(1000);
                float speed = velocity.getYVelocity();
                velocity.recycle();
                dragging = false;
                settle(Math.abs(speed) > flingVelocity ? speed < 0
                        : dragProgress < 0.5f ? progress > 0.25f : progress > 0.75f);
                break;
            default:
                break;
        }
        return true;
    }
}

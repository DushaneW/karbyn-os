package os.karbyn.lock;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.Application;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

/** Locks the app shortly after its last screen has disappeared. */
public abstract class LockedApp extends Application
        implements Application.ActivityLifecycleCallbacks {
    /**
     * Enough to get from one screen to the next. It has to stay well below the ten seconds after
     * which Android freezes apps in the background: a frozen app could not lock itself any more.
     */
    private static final long LOCK_MILLIS = 3000;
    private static final long RESULT_MILLIS = 120_000;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable close = () -> lock().close();
    private long delay = LOCK_MILLIS;
    private int started;

    public static LockedApp of(Context context) {
        return (LockedApp) context.getApplicationContext();
    }

    public abstract Lock lock();

    /** Main thread only. */
    public void lockIfHidden() {
        if (started == 0) {
            main.removeCallbacks(close);
            main.postDelayed(close, delay);
        }
    }

    /**
     * Leaves two minutes to pick or take a picture in another app. The alarm wakes this app up in
     * case it was frozen by then. Apps that use this need the permission USE_EXACT_ALARM, because
     * other alarms can be minutes late.
     */
    public void expectResult() {
        delay = RESULT_MILLIS;
        PendingIntent wake = PendingIntent.getBroadcast(this, 0,
                new Intent(this, LockReceiver.class), PendingIntent.FLAG_IMMUTABLE);
        getSystemService(AlarmManager.class).setExactAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                SystemClock.elapsedRealtime() + RESULT_MILLIS, wake);
    }

    void resultTimeOver() {
        delay = LOCK_MILLIS;
        lockIfHidden();
    }

    @Override
    public void onCreate() {
        super.onCreate();
        registerActivityLifecycleCallbacks(this);
    }

    @Override
    public void onActivityStarted(Activity activity) {
        started++;
        delay = LOCK_MILLIS;
        main.removeCallbacks(close);
        lock().cancelClose();
    }

    @Override
    public void onActivityStopped(Activity activity) {
        started--;
        lockIfHidden();
    }

    @Override
    public void onActivityCreated(Activity activity, Bundle state) {}

    @Override
    public void onActivityResumed(Activity activity) {}

    @Override
    public void onActivityPaused(Activity activity) {}

    @Override
    public void onActivitySaveInstanceState(Activity activity, Bundle state) {}

    @Override
    public void onActivityDestroyed(Activity activity) {}
}

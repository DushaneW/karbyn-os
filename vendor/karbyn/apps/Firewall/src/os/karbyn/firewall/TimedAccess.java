package os.karbyn.firewall;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.concurrent.TimeUnit;

/**
 * Internet access that ends by itself. Measured with a clock that nobody can set, which starts
 * again with the phone: a restart ends all timed access.
 */
final class TimedAccess {
    private static final String BOOT = "boot";

    private final Context context;
    private final InternetPermission internet;
    /** The boot count, and the end of the access by user ID. */
    private final SharedPreferences ends;

    TimedAccess(Context context) {
        this.context = context;
        internet = new InternetPermission(context);
        ends = context.createDeviceProtectedStorageContext()
                .getSharedPreferences("timed", Context.MODE_PRIVATE);
    }

    boolean allow(int uid, int minutes) {
        long end = SystemClock.elapsedRealtime() + TimeUnit.MINUTES.toMillis(minutes);
        // Written before the access is given: a crash must not leave it without an end.
        ends.edit().putInt(BOOT, bootCount()).putLong(Integer.toString(uid), end).commit();
        schedule(uid, end);
        return internet.set(uid, true);
    }

    /** Milliseconds, or 0 without a limit. */
    long remaining(int uid) {
        long end = ends.getLong(Integer.toString(uid), 0);
        return end == 0 ? 0 : Math.max(1, end - SystemClock.elapsedRealtime());
    }

    /** For access that was changed by hand. */
    void forget(int uid) {
        ends.edit().remove(Integer.toString(uid)).apply();
        context.getSystemService(AlarmManager.class).cancel(alarm(uid));
    }

    void end(int uid) {
        long end = ends.getLong(Integer.toString(uid), 0);
        // A late alarm must not block an app that was allowed again in the meantime.
        if (end != 0 && end <= SystemClock.elapsedRealtime()) {
            internet.set(uid, false);
            forget(uid);
        }
    }

    /** After a restart of the phone or of this app. */
    void restore() {
        boolean restarted = ends.getInt(BOOT, 0) != bootCount();
        for (String name : new ArrayList<>(ends.getAll().keySet())) {
            if (name.equals(BOOT)) {
                continue;
            }
            int uid = Integer.parseInt(name);
            if (restarted) {
                internet.set(uid, false);
                forget(uid);
            } else {
                schedule(uid, ends.getLong(name, 0));
            }
        }
    }

    private void schedule(int uid, long end) {
        context.getSystemService(AlarmManager.class).setExactAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP, end, alarm(uid));
    }

    private PendingIntent alarm(int uid) {
        Intent intent = FirewallReceiver.intent(context, FirewallReceiver.END, uid);
        return PendingIntent.getBroadcast(context, uid, intent, PendingIntent.FLAG_IMMUTABLE);
    }

    private int bootCount() {
        return Settings.Global.getInt(context.getContentResolver(), Settings.Global.BOOT_COUNT, 0);
    }
}

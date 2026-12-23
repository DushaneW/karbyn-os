package os.karbyn.shield;

import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.telephony.TelephonyManager;
import android.util.Log;

/** Restarts a locked phone when somebody plugs in a cable or takes the SIM card out. */
final class Tripwires extends BroadcastReceiver {
    static final int GRACE_SECONDS = 30;
    private static final String TAG = "KarbynShield";
    private static final String CHANNEL = "warning";
    private static final String SIM_STATE_CHANGED = "android.intent.action.SIM_STATE_CHANGED";
    private static final int WIRED = BatteryManager.BATTERY_PLUGGED_AC | BatteryManager.BATTERY_PLUGGED_USB;

    private final Context context;
    private final Preferences preferences;
    private final KeyguardManager keyguard;
    private final TelephonyManager telephony;
    private final PowerManager.WakeLock awake;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable restart = this::restartIfLocked;
    private boolean hadSim;

    Tripwires(Context context) {
        this.context = context;
        preferences = new Preferences(context);
        keyguard = context.getSystemService(KeyguardManager.class);
        telephony = context.getSystemService(TelephonyManager.class);
        awake = context.getSystemService(PowerManager.class)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "karbyn:tripwire");
        awake.setReferenceCounted(false);
    }

    void start() {
        hadSim = hasSim();
        IntentFilter filter = new IntentFilter(Intent.ACTION_POWER_CONNECTED);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        filter.addAction(SIM_STATE_CHANGED);
        context.registerReceiver(this, filter);
    }

    @Override
    public void onReceive(Context unused, Intent intent) {
        String action = intent.getAction();
        if (Intent.ACTION_USER_PRESENT.equals(action)) {
            PasswordWatch.unlocked();
            cancel();
        } else if (Intent.ACTION_POWER_CONNECTED.equals(action)) {
            if (preferences.get(Preferences.CABLE) && keyguard.isDeviceLocked() && isWired()) {
                warn();
            }
        } else {
            boolean removed = hadSim && isSimAbsent();
            if (removed && preferences.get(Preferences.SIM) && keyguard.isDeviceLocked()) {
                Log.i(TAG, "the SIM card was removed from the locked phone");
                Panic.trigger(context, false);
            }
            hadSim = hasSim() || hadSim && !removed;
        }
    }

    /** Pulling the cable out again does not stop the countdown, only unlocking does. */
    private void warn() {
        Log.i(TAG, "a cable was connected to the locked phone");
        awake.acquire((GRACE_SECONDS + 5) * 1000L);
        handler.removeCallbacks(restart);
        handler.postDelayed(restart, GRACE_SECONDS * 1000L);
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        NotificationChannel channel = new NotificationChannel(CHANNEL,
                context.getString(R.string.app_name), NotificationManager.IMPORTANCE_HIGH);
        channel.enableVibration(true);
        manager.createNotificationChannel(channel);
        manager.notify(1, new Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.shield)
                .setColor(context.getColor(R.color.accent))
                .setContentTitle(context.getString(R.string.cable_connected))
                .setContentText(context.getString(R.string.unlock_now, GRACE_SECONDS))
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setTimeoutAfter(GRACE_SECONDS * 1000L)
                .build());
    }

    private void restartIfLocked() {
        if (keyguard.isDeviceLocked()) {
            Panic.trigger(context, false);
        }
        cancel();
    }

    private void cancel() {
        handler.removeCallbacks(restart);
        context.getSystemService(NotificationManager.class).cancel(1);
        if (awake.isHeld()) {
            awake.release();
        }
    }

    /** Putting the phone on a wireless charger is no attack through a cable. */
    private boolean isWired() {
        Intent battery = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int plugged = battery == null ? 0 : battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
        // Right after plugging in the battery state can still be the old one: assume the worst.
        return plugged == 0 || (plugged & WIRED) != 0;
    }

    private boolean hasSim() {
        for (int slot = 0; slot < telephony.getActiveModemCount(); slot++) {
            int state = telephony.getSimState(slot);
            if (state != TelephonyManager.SIM_STATE_ABSENT && !isUndecided(state)) {
                return true;
            }
        }
        return false;
    }

    /** Certain only when every slot says so: in airplane mode a card can be just not ready. */
    private boolean isSimAbsent() {
        for (int slot = 0; slot < telephony.getActiveModemCount(); slot++) {
            if (telephony.getSimState(slot) != TelephonyManager.SIM_STATE_ABSENT) {
                return false;
            }
        }
        return true;
    }

    private static boolean isUndecided(int state) {
        return state == TelephonyManager.SIM_STATE_UNKNOWN
                || state == TelephonyManager.SIM_STATE_NOT_READY;
    }
}

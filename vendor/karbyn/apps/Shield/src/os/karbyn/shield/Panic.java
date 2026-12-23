package os.karbyn.shield;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.PowerManager;
import android.util.Log;

/**
 * Brings the phone into the state before the first unlock. The encryption keys are gone from
 * memory then, and only the password brings them back.
 */
final class Panic {
    private static final String TAG = "KarbynShield";
    /** Handled by the system's own shutdown screen. */
    private static final String REQUEST_SHUTDOWN = "com.android.internal.intent.action.REQUEST_SHUTDOWN";
    private static final String CONFIRM = "android.intent.extra.KEY_CONFIRM";

    private Panic() {}

    /** Only the system can grant these, so the app is useless on other systems. */
    static boolean isAvailable(Context context) {
        return context.checkSelfPermission(Manifest.permission.REBOOT)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** Does not return when it works. */
    static void trigger(Context context, boolean powerOff) {
        if (powerOff) {
            try {
                context.startActivity(new Intent(REQUEST_SHUTDOWN).putExtra(CONFIRM, false)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return;
            } catch (ActivityNotFoundException | SecurityException e) {
                Log.e(TAG, "cannot power off, restarting instead", e);
            }
        }
        context.getSystemService(PowerManager.class).reboot(null);
    }
}

package os.karbyn.shield;

import android.app.KeyguardManager;
import android.app.admin.DeviceAdminReceiver;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.UserHandle;
import android.util.Log;

/**
 * Restarts a locked phone after several wrong passwords. The system reports wrong passwords only
 * to device administrators. This one asks for nothing else and never sees a password.
 */
public final class PasswordWatch extends DeviceAdminReceiver {
    private static final int LIMIT = 5;
    private static final String TAG = "KarbynShield";

    /** Lives as long as the process, which the system keeps running. */
    private static int wrong;

    static boolean isOn(Context context) {
        return context.getSystemService(DevicePolicyManager.class).isAdminActive(name(context));
    }

    /** Opens the system's question whether this app may watch. */
    static Intent ask(Context context) {
        return new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, name(context))
                .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                        context.getString(R.string.wrong_password_reason));
    }

    static void turnOff(Context context) {
        context.getSystemService(DevicePolicyManager.class).removeActiveAdmin(name(context));
    }

    /** A fingerprint counts too, while the system itself would go on counting. */
    static void unlocked() {
        wrong = 0;
    }

    @Override
    public void onPasswordFailed(Context context, Intent intent, UserHandle user) {
        if (!context.getSystemService(KeyguardManager.class).isDeviceLocked()) {
            return;
        }
        wrong++;
        if (wrong >= LIMIT && Panic.isAvailable(context)) {
            Log.i(TAG, "too many wrong passwords");
            Panic.trigger(context, false);
        }
    }

    @Override
    public void onPasswordSucceeded(Context context, Intent intent, UserHandle user) {
        unlocked();
    }

    private static ComponentName name(Context context) {
        return new ComponentName(context, PasswordWatch.class);
    }
}

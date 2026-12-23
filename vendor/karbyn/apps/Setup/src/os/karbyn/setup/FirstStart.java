package os.karbyn.setup;

import android.app.admin.DevicePolicyManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.util.Log;

/**
 * Lets Shield count wrong passwords from the first day. Apps can only ask the user for this, and
 * the system itself cannot be told in a configuration file. Afterwards the user decides: this
 * receiver switches itself off and does not change anything again.
 */
public final class FirstStart extends BroadcastReceiver {
    private static final String TAG = "KarbynSetup";
    private static final ComponentName WATCH =
            new ComponentName("os.karbyn.shield", "os.karbyn.shield.PasswordWatch");

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            return;
        }
        try {
            // Not part of the public SDK.
            DevicePolicyManager.class.getMethod("setActiveAdmin", ComponentName.class, boolean.class)
                    .invoke(context.getSystemService(DevicePolicyManager.class), WATCH, false);
        } catch (ReflectiveOperationException e) {
            Log.e(TAG, "cannot switch on the password watch", e);
            return;
        }
        context.getPackageManager().setComponentEnabledSetting(
                new ComponentName(context, FirstStart.class),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
    }
}

package os.karbyn.lock;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Locks an app that waited too long for another one. */
public final class LockReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        LockedApp.of(context).resultTimeOver();
    }
}

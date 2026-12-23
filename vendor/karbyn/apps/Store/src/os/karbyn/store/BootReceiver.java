package os.karbyn.store;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.UserManager;

/** Gets the first apps on the first day, and looks for updates every day. */
public final class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            return;
        }
        Engine engine = Engine.get(context);
        if (engine.preferences().isFirstStart()
                && context.getSystemService(UserManager.class).isSystemUser()) {
            for (Catalog.Entry entry : Catalog.ENTRIES) {
                if (entry.first) {
                    engine.want(entry.app);
                }
            }
            WorkJob.onFirstDay(context);
        }
        WorkJob.everyDay(context);
    }
}

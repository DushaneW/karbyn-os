package os.karbyn.firewall;

import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Ends timed access and answers the button of the notification about a new app. */
public final class FirewallReceiver extends BroadcastReceiver {
    static final String END = "os.karbyn.firewall.END";
    static final String ALLOW = "os.karbyn.firewall.ALLOW";
    private static final String UID = "uid";

    static Intent intent(Context context, String action, int uid) {
        return new Intent(context, FirewallReceiver.class).setAction(action).putExtra(UID, uid);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        int uid = intent.getIntExtra(UID, -1);
        if (END.equals(intent.getAction())) {
            new TimedAccess(context).end(uid);
        } else if (ALLOW.equals(intent.getAction())) {
            new InternetPermission(context).set(uid, true);
            context.getSystemService(NotificationManager.class).cancel(uid);
        }
        FirewallApp.changed();
    }
}

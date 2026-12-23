package os.karbyn.firewall;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.util.Log;

/**
 * Takes the internet from apps right after they were installed, unless this is switched off. Apps
 * from Karbyn Store keep it: it offers only a few, and none of them works without a network.
 */
final class NewApps extends BroadcastReceiver {
    private static final String TAG = "KarbynFirewall";
    private static final String STORE = "os.karbyn.store";
    private static final String BLOCK = "block-new";
    private static final String OFFLINE = "offline:";
    private static final String CHANNEL = "new-apps";

    static boolean areBlocked(Context context) {
        return preferences(context).getBoolean(BLOCK, true);
    }

    static void setBlocked(Context context, boolean blocked) {
        preferences(context).edit().putBoolean(BLOCK, blocked).apply();
    }

    private static SharedPreferences preferences(Context context) {
        return context.createDeviceProtectedStorageContext()
                .getSharedPreferences("settings", Context.MODE_PRIVATE);
    }

    /** The system does not wake apps up for this broadcast, so the process has to keep running. */
    void register(Context context) {
        IntentFilter filter = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
        filter.addDataScheme("package");
        context.registerReceiver(this, filter);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        Uri data = intent.getData();
        int uid = intent.getIntExtra(Intent.EXTRA_UID, -1);
        if (data == null || uid < 0) {
            return;
        }
        String app = data.getSchemeSpecificPart();
        boolean wasOffline = setOffline(context, app, !wantsInternet(context, app));
        // An update may ask for the internet for the first time. That counts as new, too.
        boolean isNew = wasOffline || !intent.getBooleanExtra(Intent.EXTRA_REPLACING, false);
        if (!isNew || !areBlocked(context) || isFromStore(context, app)) {
            return;
        }
        InternetPermission internet = new InternetPermission(context);
        if (internet.isChangeable() && internet.isGranted(uid)) {
            internet.set(uid, false);
            notify(context, uid, app);
            FirewallApp.changed();
        }
    }

    /** Remembers apps that cannot use the internet. Tells whether this one was among them. */
    private static boolean setOffline(Context context, String app, boolean offline) {
        SharedPreferences preferences = preferences(context);
        boolean before = preferences.getBoolean(OFFLINE + app, false);
        SharedPreferences.Editor editor = preferences.edit();
        (offline ? editor.putBoolean(OFFLINE + app, true) : editor.remove(OFFLINE + app)).apply();
        return before;
    }

    private static boolean wantsInternet(Context context, String app) {
        try {
            return InternetPermission.isWantedBy(context.getPackageManager()
                    .getPackageInfo(app, PackageManager.GET_PERMISSIONS));
        } catch (PackageManager.NameNotFoundException e) {
            return true;
        }
    }

    private static boolean isFromStore(Context context, String app) {
        try {
            // Anybody can name an installer, but the system itself notes who started it.
            return STORE.equals(context.getPackageManager().getInstallSourceInfo(app)
                    .getInitiatingPackageName());
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private static void notify(Context context, int uid, String name) {
        CharSequence label;
        try {
            PackageManager packages = context.getPackageManager();
            ApplicationInfo info = packages.getApplicationInfo(name, 0);
            label = info.loadLabel(packages);
        } catch (PackageManager.NameNotFoundException e) {
            Log.w(TAG, "a new app has disappeared again");
            return;
        }
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL,
                context.getString(R.string.block_new), NotificationManager.IMPORTANCE_DEFAULT));
        Notification.Action allow = new Notification.Action.Builder(null,
                context.getString(R.string.allow), PendingIntent.getBroadcast(context, uid,
                        FirewallReceiver.intent(context, FirewallReceiver.ALLOW, uid),
                        PendingIntent.FLAG_IMMUTABLE))
                .setAuthenticationRequired(true)
                .build();
        manager.notify(uid, new Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.icon_wall)
                .setColor(context.getColor(R.color.accent))
                .setContentTitle(context.getString(R.string.new_app_blocked, label))
                .setContentText(context.getString(R.string.new_app_text))
                .setContentIntent(PendingIntent.getActivity(context, 0,
                        new Intent(context, FirewallActivity.class), PendingIntent.FLAG_IMMUTABLE))
                .setAutoCancel(true)
                .addAction(allow)
                .build());
    }
}

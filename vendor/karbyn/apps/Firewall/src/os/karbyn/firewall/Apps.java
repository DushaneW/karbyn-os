package os.karbyn.firewall;

import android.app.usage.NetworkStats;
import android.app.usage.NetworkStatsManager;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.os.Process;
import android.util.Log;
import android.util.SparseArray;

import java.text.Collator;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import os.karbyn.icons.AppIcons;

/** Finds all apps that want internet access and how much each of them sent. */
final class Apps {
    static final int DAYS = 7;
    private static final String TAG = "KarbynFirewall";

    private final Context context;
    private final PackageManager packages;
    private final InternetPermission internet;
    private final TimedAccess timed;

    Apps(Context context) {
        this.context = context;
        packages = context.getPackageManager();
        internet = new InternetPermission(context);
        timed = new TimedAccess(context);
    }

    /** Slow. The apps that sent the most come first. */
    List<App> load() {
        AppIcons icons = new AppIcons(context, false);
        SparseArray<App> byUid = new SparseArray<>();
        for (PackageInfo info : packages.getInstalledPackages(PackageManager.GET_PERMISSIONS)) {
            ApplicationInfo application = info.applicationInfo;
            if (application == null || application.uid < Process.FIRST_APPLICATION_UID
                    || !InternetPermission.isWantedBy(info) || internet.isFixed(info.packageName)) {
                continue;
            }
            App app = byUid.get(application.uid);
            if (app == null) {
                app = new App(application.uid);
                update(app);
                byUid.put(application.uid, app);
            }
            boolean component = (application.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                    && packages.getLaunchIntentForPackage(info.packageName) == null;
            // Of several packages the one with an icon gives the row its name.
            if (app.label == null || app.component && !component) {
                app.label = application.loadLabel(packages).toString();
                app.icon = component ? icons.component() : icons.look(application, Process.myUserHandle(),
                        () -> application.icon == 0 ? null : application.loadIcon(packages));
                app.component = component;
            }
        }
        addTraffic(byUid, ConnectivityManager.TYPE_WIFI);
        addTraffic(byUid, ConnectivityManager.TYPE_MOBILE);

        List<App> apps = new ArrayList<>();
        for (int i = 0; i < byUid.size(); i++) {
            apps.add(byUid.valueAt(i));
        }
        Collator collator = Collator.getInstance();
        apps.sort((a, b) -> a.sent != b.sent ? Long.compare(b.sent, a.sent)
                : collator.compare(a.label, b.label));
        return apps;
    }

    /** Permanently. Returns false when the system refused. */
    boolean setAllowed(App app, boolean allowed) {
        timed.forget(app.uid);
        boolean done = internet.set(app.uid, allowed);
        update(app);
        return done;
    }

    boolean allowFor(App app, int minutes) {
        boolean done = timed.allow(app.uid, minutes);
        update(app);
        return done;
    }

    private void update(App app) {
        app.allowed = internet.isGranted(app.uid);
        long remaining = app.allowed ? timed.remaining(app.uid) : 0;
        app.end = remaining == 0 ? 0 : System.currentTimeMillis() + remaining;
    }

    private void addTraffic(SparseArray<App> byUid, int network) {
        NetworkStatsManager statistics = context.getSystemService(NetworkStatsManager.class);
        long now = System.currentTimeMillis();
        try (NetworkStats rows = statistics.querySummary(
                network, null, now - TimeUnit.DAYS.toMillis(DAYS), now)) {
            NetworkStats.Bucket row = new NetworkStats.Bucket();
            while (rows != null && rows.getNextBucket(row)) {
                App app = byUid.get(row.getUid());
                if (app != null) {
                    app.sent += row.getTxBytes();
                }
            }
        } catch (Exception e) {
            // The list is still useful without the numbers.
            Log.w(TAG, "no traffic statistics", e);
        }
    }
}

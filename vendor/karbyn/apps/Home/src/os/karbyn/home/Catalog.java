package os.karbyn.home;

import android.content.Context;
import android.content.Intent;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.UserHandle;
import android.os.UserManager;

import java.text.Collator;
import java.util.ArrayList;
import java.util.List;

import os.karbyn.icons.AppIcons;

/** Loads the installed apps and picks their icons. For a background thread. */
final class Catalog {
    private final Context context;
    private final PackageManager packages;
    private final AppIcons icons;

    /** The context needs the theme, because the icons use its accent color. */
    Catalog(Context context, boolean originalIcons) {
        this.context = context;
        packages = context.getPackageManager();
        icons = new AppIcons(context, originalIcons);
    }

    List<App> load() {
        LauncherApps launcher = context.getSystemService(LauncherApps.class);
        UserManager users = context.getSystemService(UserManager.class);
        List<App> apps = new ArrayList<>();
        for (UserHandle user : launcher.getProfiles()) {
            for (LauncherActivityInfo info : launcher.getActivityList(null, user)) {
                if (info.getComponentName().getPackageName().equals(context.getPackageName())) {
                    continue;
                }
                CharSequence label = packages.getUserBadgedLabel(info.getLabel(), user);
                apps.add(new App(info.getComponentName(), user, users.getSerialNumberForUser(user),
                        label.toString(), icons.look(info.getApplicationInfo(), user,
                                () -> info.getActivityInfo().getIconResource() == 0
                                        ? null : info.getIcon(0))));
            }
        }
        Collator collator = Collator.getInstance();
        apps.sort((a, b) -> collator.compare(a.label, b.label));
        return apps;
    }

    /** The app that answers an intent by default. */
    static App find(Context context, List<App> apps, Intent intent) {
        ResolveInfo resolved = context.getPackageManager()
                .resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY);
        String name = resolved == null ? null : resolved.activityInfo.packageName;
        App first = null;
        for (App app : apps) {
            if (app.component.getPackageName().equals(name)) {
                return app;
            }
        }
        // Without a default the system answers with its own chooser: take any app that can do it.
        for (ResolveInfo candidate : context.getPackageManager().queryIntentActivities(intent, 0)) {
            for (App app : apps) {
                if (first == null && app.component.getPackageName()
                        .equals(candidate.activityInfo.packageName)) {
                    first = app;
                }
            }
        }
        return first;
    }

    static App find(List<App> apps, String packageName) {
        for (App app : apps) {
            if (app.component.getPackageName().equals(packageName)) {
                return app;
            }
        }
        return null;
    }
}

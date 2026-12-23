package os.karbyn.firewall;

import android.Manifest;
import android.app.ActivityManager;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.PermissionInfo;
import android.os.Process;
import android.os.UserHandle;
import android.util.Log;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * GrapheneOS makes INTERNET a permission that can be taken away. The kernel enforces it, so a
 * blocked app stays blocked while the phone starts and when this app is not running. Packages that
 * share a user ID also share the permission.
 *
 * <p>The methods to change permissions are system API, which the public SDK leaves out.
 */
final class InternetPermission {
    private static final String TAG = "KarbynFirewall";
    private static final String NAME = Manifest.permission.INTERNET;
    private static final int USER_SET = 1;
    private static final int USER_FIXED = 1 << 1;
    private static final int SYSTEM_FIXED = 1 << 4;

    private final Context context;
    private final PackageManager packages;
    private final UserHandle user = Process.myUserHandle();

    InternetPermission(Context context) {
        this.context = context;
        packages = context.getPackageManager();
    }

    /** False on other systems, where every app gets this permission when it is installed. */
    boolean isChangeable() {
        try {
            PermissionInfo info = packages.getPermissionInfo(NAME, 0);
            return info.getProtection() == PermissionInfo.PROTECTION_DANGEROUS
                    && context.checkSelfPermission("android.permission.REVOKE_RUNTIME_PERMISSIONS")
                    == PackageManager.PERMISSION_GRANTED;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    static boolean isWantedBy(PackageInfo app) {
        return app.requestedPermissions != null
                && Arrays.asList(app.requestedPermissions).contains(NAME);
    }

    boolean isGranted(int uid) {
        for (String app : wantedBy(uid)) {
            if (packages.checkPermission(NAME, app) == PackageManager.PERMISSION_GRANTED) {
                return true;
            }
        }
        return false;
    }

    /** The system needs these apps online and refuses changes. */
    boolean isFixed(String app) {
        try {
            int flags = (int) PackageManager.class
                    .getMethod("getPermissionFlags", String.class, String.class, UserHandle.class)
                    .invoke(packages, NAME, app, user);
            return (flags & SYSTEM_FIXED) != 0;
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    /**
     * The system ends an app that loses the permission, which closes its connections.
     *
     * @return false when the system refused
     */
    boolean set(int uid, boolean allowed) {
        try {
            for (String app : wantedBy(uid)) {
                // Without this mark the system gives the permission back to its own apps.
                PackageManager.class.getMethod("updatePermissionFlags", String.class, String.class,
                        int.class, int.class, UserHandle.class)
                        .invoke(packages, NAME, app, USER_SET | USER_FIXED, USER_SET, user);
                PackageManager.class.getMethod(
                        allowed ? "grantRuntimePermission" : "revokeRuntimePermission",
                        String.class, String.class, UserHandle.class).invoke(packages, app, NAME, user);
                if (allowed) {
                    // An app that was started without the permission stays offline until it ends.
                    context.getSystemService(ActivityManager.class).killBackgroundProcesses(app);
                }
            }
        } catch (ReflectiveOperationException e) {
            Log.e(TAG, "cannot change the permission", e);
        }
        return isGranted(uid) == allowed;
    }

    private List<String> wantedBy(int uid) {
        List<String> found = new ArrayList<>();
        String[] names = packages.getPackagesForUid(uid);
        for (String name : names == null ? new String[0] : names) {
            try {
                if (isWantedBy(packages.getPackageInfo(name, PackageManager.GET_PERMISSIONS))) {
                    found.add(name);
                }
            } catch (PackageManager.NameNotFoundException e) {
                // Uninstalled in the meantime.
            }
        }
        return found;
    }
}

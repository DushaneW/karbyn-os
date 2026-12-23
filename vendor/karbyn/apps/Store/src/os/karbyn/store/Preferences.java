package os.karbyn.store;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/** What has to survive the end of the process. */
final class Preferences {
    private static final String WANTED = "wanted";
    private static final String AUTOMATIC = "automatic";
    private static final String STARTED = "started";
    private static final String INSTALLED = "installed:";
    private static final String PARTIAL = "partial:";

    private final SharedPreferences values;

    Preferences(Context context) {
        values = context.getSharedPreferences("store", Context.MODE_PRIVATE);
    }

    /** Apps that wait for being installed or updated. */
    synchronized Set<String> wanted() {
        return new LinkedHashSet<>(values.getStringSet(WANTED, Collections.emptySet()));
    }

    synchronized void setWanted(String app, boolean wanted) {
        Set<String> apps = wanted();
        if (wanted ? apps.add(app) : apps.remove(app)) {
            values.edit().putStringSet(WANTED, apps).apply();
        }
    }

    boolean isAutomatic() {
        return values.getBoolean(AUTOMATIC, true);
    }

    void setAutomatic(boolean automatic) {
        values.edit().putBoolean(AUTOMATIC, automatic).apply();
    }

    /** True once. */
    boolean isFirstStart() {
        boolean first = !values.getBoolean(STARTED, false);
        values.edit().putBoolean(STARTED, true).apply();
        return first;
    }

    /** The id of the release that was installed last. */
    String installed(String app) {
        return values.getString(INSTALLED + app, null);
    }

    void setInstalled(String app, String release) {
        values.edit().putString(INSTALLED + app, release).remove(PARTIAL + app).apply();
    }

    /** The release that an unfinished download belongs to. */
    String partial(String app) {
        return values.getString(PARTIAL + app, null);
    }

    void setPartial(String app, String release) {
        values.edit().putString(PARTIAL + app, release).apply();
    }
}

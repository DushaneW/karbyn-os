package os.karbyn.home;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Everything the user can choose. */
final class Look {
    static final int[] ACCENTS = {R.style.Accent_Lime, R.style.Accent_Ice, R.style.Accent_Sky,
            R.style.Accent_Lilac, R.style.Accent_Coral, R.style.Accent_Amber};
    static final int[] ACCENT_COLORS = {R.color.accent, R.color.accent_ice, R.color.accent_sky,
            R.color.accent_lilac, R.color.accent_coral, R.color.accent_amber};
    static final int MAX_HOME = 12;
    static final int MAX_DOCK = 5;

    private static final String ACCENT = "accent";
    private static final String ORIGINAL_ICONS = "original-icons";
    private static final String LABELS = "labels";
    private static final String WALLPAPER = "wallpaper";
    private static final String PLACED = "placed:";
    static final String HOME = "home";
    static final String DOCK = "dock";

    private final SharedPreferences preferences;

    Look(Context context) {
        preferences = context.getSharedPreferences("look", Context.MODE_PRIVATE);
    }

    int accent() {
        return Math.min(preferences.getInt(ACCENT, 0), ACCENTS.length - 1);
    }

    void setAccent(int accent) {
        preferences.edit().putInt(ACCENT, accent).apply();
    }

    boolean originalIcons() {
        return preferences.getBoolean(ORIGINAL_ICONS, false);
    }

    void setOriginalIcons(boolean original) {
        preferences.edit().putBoolean(ORIGINAL_ICONS, original).apply();
    }

    boolean labels() {
        return preferences.getBoolean(LABELS, true);
    }

    void setLabels(boolean labels) {
        preferences.edit().putBoolean(LABELS, labels).apply();
    }

    /** The system's id of the wallpaper that this app has set, or -1. */
    int wallpaperId() {
        return preferences.getInt(WALLPAPER, -1);
    }

    void setWallpaperId(int id) {
        preferences.edit().putInt(WALLPAPER, id).apply();
    }

    boolean isPlaced(String app) {
        return preferences.getBoolean(PLACED + app, false);
    }

    void setPlaced(String app) {
        preferences.edit().putBoolean(PLACED + app, true).apply();
    }

    /** App keys in order, or null before the first change. */
    List<String> apps(String place) {
        String saved = preferences.getString(place, null);
        if (saved == null) {
            return null;
        }
        return saved.isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(saved.split("\n")));
    }

    void setApps(String place, List<String> keys) {
        preferences.edit().putString(place, String.join("\n", keys)).apply();
    }
}

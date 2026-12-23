package os.karbyn.home;

import android.content.ComponentName;
import android.os.UserHandle;

import java.text.Normalizer;
import java.util.Locale;

import os.karbyn.icons.IconTile;

/** One entry of the app list. */
final class App {
    final ComponentName component;
    final UserHandle user;
    /** Stable id for the preferences. */
    final String key;
    final String label;
    final IconTile.Look look;
    private final String searchText;

    App(ComponentName component, UserHandle user, long userSerial, String label, IconTile.Look look) {
        this.component = component;
        this.user = user;
        this.key = component.flattenToString() + "#" + userSerial;
        this.label = label;
        this.look = look;
        searchText = simplify(label);
    }

    /** Matches the start of any word, without regard to case and accents. */
    boolean matches(String query) {
        String wanted = simplify(query.trim());
        return searchText.startsWith(wanted) || searchText.contains(" " + wanted);
    }

    static String simplify(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}+", "")
                .replace('ł', 'l').replace('Ł', 'l').toLowerCase(Locale.ROOT);
    }
}

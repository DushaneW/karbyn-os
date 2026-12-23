package os.karbyn.icons;

import android.app.SearchManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.UserHandle;
import android.provider.AlarmClock;
import android.provider.MediaStore;
import android.provider.Settings;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/** Picks the icon of an app: a glyph of our own set or the app's icon made to fit it. */
public final class AppIcons {
    public static final Intent DIAL = new Intent(Intent.ACTION_DIAL);
    public static final Intent SMS = new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"));
    public static final Intent BROWSER = new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org"));
    public static final Intent CAMERA = new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA);
    public static final Intent GALLERY = category(Intent.CATEGORY_APP_GALLERY);
    public static final Intent CLOCK = new Intent(AlarmClock.ACTION_SHOW_ALARMS);
    public static final Intent CALENDAR = category(Intent.CATEGORY_APP_CALENDAR);
    public static final Intent SETTINGS = new Intent(Settings.ACTION_SETTINGS);

    /** Grey and a little darker, so that colorful icons do not stick out between the glyphs. */
    private static final ColorFilter MUTED;

    static {
        ColorMatrix matrix = new ColorMatrix();
        matrix.setSaturation(0);
        ColorMatrix darker = new ColorMatrix();
        darker.setScale(0.86f, 0.88f, 0.84f, 1);
        matrix.postConcat(darker);
        MUTED = new ColorMatrixColorFilter(matrix);
    }

    private static final Map<String, Integer> KNOWN = new HashMap<>();

    static {
        KNOWN.put("app.attestation.auditor", R.drawable.icon_shield);
        KNOWN.put("app.grapheneos.apps", R.drawable.icon_store);
        KNOWN.put("app.grapheneos.info", R.drawable.icon_info);
        KNOWN.put("app.grapheneos.logviewer", R.drawable.icon_terminal);
        KNOWN.put("app.grapheneos.pdfviewer", R.drawable.icon_document);
        KNOWN.put("com.android.stk", R.drawable.icon_sim);
        KNOWN.put("os.karbyn.calls", R.drawable.icon_calls);
        KNOWN.put("os.karbyn.firewall", R.drawable.icon_wall);
        KNOWN.put("os.karbyn.messages", R.drawable.icon_secure_messages);
        KNOWN.put("os.karbyn.notes", R.drawable.icon_notes);
        KNOWN.put("os.karbyn.phone", R.drawable.icon_phone);
        KNOWN.put("os.karbyn.sms", R.drawable.icon_messages);
        KNOWN.put("os.karbyn.share", R.drawable.icon_safe_share);
        KNOWN.put("os.karbyn.shield", R.drawable.icon_guard);
        KNOWN.put("os.karbyn.store", R.drawable.icon_store);
        KNOWN.put("os.karbyn.vault", R.drawable.icon_vault);
    }

    private final Context context;
    private final PackageManager packages;
    private final boolean original;
    /** What the other apps of the system can do. Null until somebody asks, because it is slow. */
    private Map<String, Integer> glyphs;

    /**
     * The context needs a theme with the accent attribute.
     *
     * @param original keeps the colors and glyphs of the apps
     */
    public AppIcons(Context context, boolean original) {
        this.context = context;
        this.original = original;
        packages = context.getPackageManager();
    }

    private Integer glyphFor(String app) {
        Integer known = KNOWN.get(app);
        if (known != null) {
            return known;
        }
        if (glyphs == null) {
            findGlyphs();
        }
        return glyphs.get(app);
    }

    private void findGlyphs() {
        glyphs = new HashMap<>();
        // Later entries win where an app does several things.
        glyph(new Intent(SearchManager.INTENT_ACTION_GLOBAL_SEARCH), R.drawable.icon_search);
        glyph(category(Intent.CATEGORY_APP_FILES), R.drawable.icon_files);
        glyph(category(Intent.CATEGORY_APP_MUSIC), R.drawable.icon_music);
        glyph(category(Intent.CATEGORY_APP_MAPS), R.drawable.icon_map);
        glyph(category(Intent.CATEGORY_APP_EMAIL), R.drawable.icon_mail);
        glyph(category(Intent.CATEGORY_APP_MARKET), R.drawable.icon_store);
        glyph(category(Intent.CATEGORY_APP_CALCULATOR), R.drawable.icon_calculator);
        glyph(BROWSER, R.drawable.icon_browser);
        glyph(CAMERA, R.drawable.icon_camera);
        glyph(GALLERY, R.drawable.icon_gallery);
        glyph(category(Intent.CATEGORY_APP_CONTACTS), R.drawable.icon_contacts);
        glyph(CALENDAR, R.drawable.icon_calendar);
        glyph(CLOCK, R.drawable.icon_clock);
        glyph(SMS, R.drawable.icon_messages);
        glyph(DIAL, R.drawable.icon_phone);
        glyph(SETTINGS, R.drawable.icon_settings);
    }

    /** The icon is only asked for when no glyph fits, and may be null when the app has none. */
    public IconTile.Look look(ApplicationInfo app, UserHandle user, Supplier<Drawable> icon) {
        boolean ours = app.packageName.startsWith("os.karbyn.");
        boolean system = (app.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
        // Installed apps keep their own mark: two browsers must not look the same.
        Integer glyph = !original && (ours || system) ? glyphFor(app.packageName) : null;
        if (glyph != null) {
            return glyph(glyph);
        }
        Drawable own = icon.get();
        if (own == null) {
            return glyph(R.drawable.icon_app);
        }
        if (own instanceof AdaptiveIconDrawable && !original) {
            Drawable monochrome = ((AdaptiveIconDrawable) own).getMonochrome();
            if (monochrome != null) {
                Drawable tinted = monochrome.mutate();
                tinted.setTint(context.getColor(R.color.text));
                // The safe zone is the middle two thirds of the layer.
                return new IconTile.Look(new Zoomed(tinted, 1.9f), false);
            }
        }
        if (!original) {
            own = own.mutate();
            own.setColorFilter(MUTED);
        }
        // Icons from before Android 8 have any shape, so they stand on a tile.
        return new IconTile.Look(packages.getUserBadgedIcon(own, user),
                own instanceof AdaptiveIconDrawable);
    }

    /** For parts of the system that nobody opens. */
    public IconTile.Look component() {
        return glyph(R.drawable.icon_component);
    }

    private IconTile.Look glyph(int drawable) {
        return new IconTile.Look(context.getDrawable(drawable), false);
    }

    private void glyph(Intent intent, int drawable) {
        for (ResolveInfo match : packages.queryIntentActivities(intent, 0)) {
            glyphs.put(match.activityInfo.packageName, drawable);
        }
    }

    private static Intent category(String category) {
        return new Intent(Intent.ACTION_MAIN).addCategory(category);
    }
}

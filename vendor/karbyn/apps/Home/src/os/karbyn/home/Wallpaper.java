package os.karbyn.home;

import android.app.WallpaperManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.util.Log;

import java.io.IOException;

/** The Karbyn wallpaper in the chosen accent color. For a background thread. */
final class Wallpaper {
    private static final String TAG = "KarbynHome";

    private Wallpaper() {}

    static void set(Context context, Look look) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inScaled = false;
        Bitmap original = BitmapFactory.decodeResource(
                context.getResources(), R.drawable.wallpaper, options);
        Bitmap colored = Bitmap.createBitmap(
                original.getWidth(), original.getHeight(), Bitmap.Config.ARGB_8888);
        Paint paint = new Paint();
        paint.setColorFilter(new ColorMatrixColorFilter(exchange(context.getColor(R.color.accent),
                context.getColor(Look.ACCENT_COLORS[look.accent()]))));
        new Canvas(colored).drawBitmap(original, 0, 0, paint);
        try {
            look.setWallpaperId(context.getSystemService(WallpaperManager.class)
                    .setBitmap(colored, null, true, WallpaperManager.FLAG_SYSTEM));
        } catch (IOException e) {
            Log.e(TAG, "wallpaper not set", e);
        }
    }

    /** Follows a change of the accent color, unless the user has chosen another picture. */
    static void update(Context context, Look look) {
        int current = context.getSystemService(WallpaperManager.class)
                .getWallpaperId(WallpaperManager.FLAG_SYSTEM);
        if (current == look.wallpaperId()) {
            set(context, look);
        }
    }

    /**
     * The picture is grey plus an amount of the first color. In grey, green equals blue, so their
     * difference tells the amount, and that much is exchanged for the second color.
     */
    private static ColorMatrix exchange(int from, int to) {
        float amount = 255f / (Color.green(from) - Color.blue(from));
        float red = amount * (Color.red(to) - Color.red(from)) / 255f;
        float green = amount * (Color.green(to) - Color.green(from)) / 255f;
        float blue = amount * (Color.blue(to) - Color.blue(from)) / 255f;
        return new ColorMatrix(new float[] {
                1, red, -red, 0, 0,
                0, 1 + green, -green, 0, 0,
                0, blue, 1 - blue, 0, 0,
                0, 0, 0, 1, 0});
    }
}

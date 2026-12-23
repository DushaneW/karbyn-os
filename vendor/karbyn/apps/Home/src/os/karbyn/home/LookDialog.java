package os.karbyn.home;

import android.app.Activity;
import android.app.Dialog;
import android.app.NotificationManager;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Switch;

/** Accent color, icon style, names and wallpaper. */
final class LookDialog {
    private LookDialog() {}

    static void show(Activity activity, Look look, Runnable changed) {
        Dialog dialog = new Dialog(activity, R.style.Sheet);
        dialog.setContentView(R.layout.look);
        LinearLayout colors = dialog.findViewById(R.id.colors);
        for (int i = 0; i < Look.ACCENT_COLORS.length; i++) {
            int accent = i;
            FrameLayout cell = new FrameLayout(activity);
            View dot = new View(activity);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(activity.getColor(Look.ACCENT_COLORS[i]));
            dot.setBackground(circle);
            int size = activity.getResources().getDimensionPixelSize(R.dimen.color_dot);
            cell.addView(dot, new FrameLayout.LayoutParams(size, size, Gravity.CENTER));
            cell.setBackgroundResource(i == look.accent() ? R.drawable.chosen : 0);
            cell.setContentDescription(activity.getString(R.string.color_number, i + 1));
            cell.setSelected(i == look.accent());
            cell.setOnClickListener(v -> {
                look.setAccent(accent);
                dialog.dismiss();
                new Thread(() -> Wallpaper.update(activity, look), "wallpaper").start();
                changed.run();
            });
            int width = activity.getResources().getDimensionPixelSize(R.dimen.color_cell);
            colors.addView(cell, new LinearLayout.LayoutParams(width, width));
            if (i + 1 < Look.ACCENT_COLORS.length) {
                colors.addView(new View(activity), new LinearLayout.LayoutParams(0, 1, 1));
            }
        }
        Switch dots = dialog.findViewById(R.id.dots);
        dots.setChecked(activity.getSystemService(NotificationManager.class)
                .isNotificationListenerAccessGranted(Dots.component(activity)));
        // Only the user can grant or withdraw this access, on a page of the system settings.
        dots.setOnCheckedChangeListener((button, checked) -> {
            dialog.dismiss();
            activity.startActivity(new Intent(
                    Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                    .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                            Dots.component(activity).flattenToString()));
        });
        Switch original = dialog.findViewById(R.id.original_icons);
        original.setChecked(look.originalIcons());
        original.setOnCheckedChangeListener((button, checked) -> {
            look.setOriginalIcons(checked);
            dialog.dismiss();
            changed.run();
        });
        Switch labels = dialog.findViewById(R.id.labels);
        labels.setChecked(look.labels());
        labels.setOnCheckedChangeListener((button, checked) -> {
            look.setLabels(checked);
            dialog.dismiss();
            changed.run();
        });
        dialog.findViewById(R.id.choose_wallpaper).setOnClickListener(v -> {
            dialog.dismiss();
            activity.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SET_WALLPAPER), null));
        });
        dialog.findViewById(R.id.karbyn_wallpaper).setOnClickListener(v -> {
            dialog.dismiss();
            new Thread(() -> Wallpaper.set(activity, look), "wallpaper").start();
        });
        WindowManager.LayoutParams window = dialog.getWindow().getAttributes();
        window.gravity = Gravity.BOTTOM;
        window.width = ViewGroup.LayoutParams.MATCH_PARENT;
        dialog.getWindow().setAttributes(window);
        dialog.show();
    }
}

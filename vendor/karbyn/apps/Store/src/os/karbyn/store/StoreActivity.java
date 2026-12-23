package os.karbyn.store;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Switch;
import android.widget.TextView;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import os.karbyn.icons.AppIcons;
import os.karbyn.icons.IconTile;
import os.karbyn.people.Avatar;

/** The apps on offer, and the way to other stores. */
public final class StoreActivity extends Activity {
    /** The store that comes with GrapheneOS and installs Google Play in a sandbox. */
    private static final String GRAPHENE = "app.grapheneos.apps";

    private final Map<Catalog.Entry, View> rows = new HashMap<>();
    private final Map<Catalog.Entry, PackageInfo> installed = new HashMap<>();
    private final Set<Catalog.Entry> loading = new HashSet<>();
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable listener = this::onChange;
    private String current;
    private Engine engine;
    private AppIcons icons;

    static String progress(Context context, int progress) {
        return progress == Engine.INSTALLING ? context.getString(R.string.installing)
                : context.getString(R.string.downloading, progress);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        // Nobody may lay a window over this one to steal taps.
        getWindow().setHideOverlayWindows(true);
        setContentView(R.layout.store);
        engine = Engine.get(this);
        icons = new AppIcons(this, false);
        LinearLayout list = findViewById(R.id.apps);
        int section = 0;
        for (Catalog.Entry entry : Catalog.ENTRIES) {
            if (entry.section != section) {
                section = entry.section;
                TextView heading = (TextView) getLayoutInflater().inflate(R.layout.heading, list, false);
                heading.setText(section);
                list.addView(heading);
            }
            View row = addRow(list, entry.name, entry.description);
            rows.put(entry, row);
        }
        Intent graphene = getPackageManager().getLaunchIntentForPackage(GRAPHENE);
        if (graphene != null) {
            View row = addRow(list, "Google Play", R.string.about_play);
            Button open = row.findViewById(R.id.action);
            open.setText(R.string.open);
            open.setOnClickListener(v -> startActivity(graphene));
        }
        Switch automatic = findViewById(R.id.automatic);
        automatic.setChecked(engine.preferences().isAutomatic());
        automatic.setOnCheckedChangeListener((view, on) -> engine.preferences().setAutomatic(on));
        engine.check();
    }

    @Override
    protected void onStart() {
        super.onStart();
        engine.addListener(listener);
        refresh();
    }

    @Override
    protected void onStop() {
        engine.removeListener(listener);
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        worker.shutdown();
        super.onDestroy();
    }

    private View addRow(LinearLayout list, String name, int description) {
        View row = getLayoutInflater().inflate(R.layout.app, list, false);
        row.<TextView>findViewById(R.id.name).setText(name);
        row.<TextView>findViewById(R.id.details).setText(description);
        row.<Avatar>findViewById(R.id.letter).setName(name);
        list.addView(row);
        return row;
    }

    /** A download changes a hundred times. Only the start and the end concern the other apps. */
    private void onChange() {
        String before = current;
        current = engine.current();
        if (current != null && current.equals(before)) {
            Catalog.Entry entry = Catalog.find(current);
            show(entry, rows.get(entry));
        } else {
            refresh();
        }
    }

    private void refresh() {
        for (Map.Entry<Catalog.Entry, View> row : rows.entrySet()) {
            installed.put(row.getKey(), engine.packages().installed(row.getKey()));
            show(row.getKey(), row.getValue());
        }
    }

    private void show(Catalog.Entry entry, View row) {
        PackageInfo app = installed.get(entry);
        boolean busy = entry.app.equals(engine.current());
        boolean waiting = engine.preferences().wanted().contains(entry.app);
        Integer error = engine.error(entry.app);

        IconTile icon = row.findViewById(R.id.icon);
        boolean hasIcon = app != null && icon.getTag() != null;
        icon.setVisibility(hasIcon ? View.VISIBLE : View.GONE);
        row.findViewById(R.id.letter).setVisibility(hasIcon ? View.GONE : View.VISIBLE);
        if (app != null && !hasIcon) {
            loadIcon(entry, app.applicationInfo, icon);
        }

        TextView details = row.findViewById(R.id.details);
        boolean failed = error != null && !busy;
        details.setTextColor(getColor(failed ? R.color.error : R.color.text_secondary));
        details.setText(busy ? progress(this, engine.progress()) : failed ? getString(error)
                : getString(waiting ? R.string.waiting : entry.description));
        ProgressBar bar = row.findViewById(R.id.progress);
        bar.setVisibility(busy ? View.VISIBLE : View.GONE);
        bar.setIndeterminate(engine.progress() == 0 || engine.progress() == Engine.INSTALLING);
        bar.setProgress(engine.progress());

        Button action = row.findViewById(R.id.action);
        boolean cancel = busy && engine.progress() != Engine.INSTALLING;
        boolean open = app != null && !waiting && !engine.isOutdated(entry.app);
        action.setEnabled(!busy || cancel);
        action.setActivated(!cancel && !open);
        action.setTextColor(getColor(!cancel && !open ? R.color.on_accent : R.color.text));
        action.setText(cancel ? R.string.cancel : open ? R.string.open
                : app == null ? R.string.install : R.string.update);
        action.setOnClickListener(v -> {
            if (cancel) {
                engine.cancel(entry.app);
            } else if (open) {
                Intent start = getPackageManager().getLaunchIntentForPackage(entry.app);
                if (start != null) {
                    startActivity(start);
                }
            } else {
                engine.want(entry.app);
                WorkJob.now(this);
            }
        });
    }

    /** Opening the resources of a large app takes a while. */
    private void loadIcon(Catalog.Entry entry, ApplicationInfo app, IconTile icon) {
        if (!loading.add(entry)) {
            return;
        }
        worker.execute(() -> {
            IconTile.Look look = icons.look(app, Process.myUserHandle(),
                    () -> app.loadIcon(getPackageManager()));
            main.post(() -> {
                loading.remove(entry);
                icon.setLook(look);
                icon.setTag(look);
                show(entry, rows.get(entry));
            });
        });
    }
}

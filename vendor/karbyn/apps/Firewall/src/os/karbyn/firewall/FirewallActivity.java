package os.karbyn.firewall;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.DateUtils;
import android.text.format.Formatter;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;

import os.karbyn.icons.IconTile;

/** All apps with a switch for their internet access. */
public final class FirewallActivity extends Activity {
    private static final int[] MINUTES = {5, 15, 60};

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Adapter adapter = new Adapter();
    private List<App> apps = new ArrayList<>();
    private Apps source;
    private EditText search;
    private TextView summary;
    private boolean changeable;
    private boolean showComponents;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        // Nobody may lay a window over this one to steal taps.
        getWindow().setHideOverlayWindows(true);
        setContentView(R.layout.firewall);
        source = new Apps(this);
        changeable = new InternetPermission(this).isChangeable();
        search = findViewById(R.id.search);
        summary = findViewById(R.id.summary);
        ListView list = findViewById(R.id.apps);
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, row, position, id) -> toggle(adapter.getItem(position)));
        findViewById(R.id.menu).setOnClickListener(this::showMenu);
        Switch blockNew = findViewById(R.id.block_new);
        blockNew.setEnabled(changeable);
        blockNew.setChecked(NewApps.areBlocked(this));
        blockNew.setOnCheckedChangeListener((view, on) -> {
            NewApps.setBlocked(this, on);
            if (on) {
                requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, 0);
            }
        });
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable text) {
                filter();
            }
        });
    }

    @Override
    protected void onStart() {
        super.onStart();
        FirewallApp.setListener(this::load);
        load();
    }

    @Override
    protected void onStop() {
        FirewallApp.setListener(() -> { });
        super.onStop();
    }

    private void load() {
        worker.execute(() -> {
            List<App> loaded = source.load();
            main.post(() -> {
                apps = loaded;
                filter();
            });
        });
    }

    @Override
    protected void onDestroy() {
        worker.shutdown();
        super.onDestroy();
    }

    private void filter() {
        String wanted = search.getText().toString().trim().toLowerCase(Locale.getDefault());
        List<App> shown = new ArrayList<>();
        int blocked = 0;
        for (App app : apps) {
            blocked += app.allowed ? 0 : 1;
            // A blocked component stays in sight, or nobody would find out why something fails.
            if ((showComponents || !app.component || !app.allowed)
                    && app.label.toLowerCase(Locale.getDefault()).contains(wanted)) {
                shown.add(app);
            }
        }
        adapter.show(shown);
        summary.setText(!changeable ? getString(R.string.unavailable)
                : blocked == 0 ? getString(R.string.intro) : getString(R.string.blocked_count, blocked));
    }

    private void showMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        MenuItem components = menu.getMenu().add(R.string.show_system);
        components.setCheckable(true).setChecked(showComponents);
        components.setOnMenuItemClickListener(item -> {
            showComponents = !showComponents;
            filter();
            return true;
        });
        menu.show();
    }

    private void toggle(App app) {
        if (!changeable) {
            return;
        }
        if (!app.allowed) {
            askHowLong(app);
        } else if (app.component) {
            new AlertDialog.Builder(this)
                    .setTitle(app.label)
                    .setMessage(R.string.system_warning)
                    .setPositiveButton(R.string.block, (dialog, which) -> block(app))
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
        } else {
            block(app);
        }
    }

    private void askHowLong(App app) {
        String[] choices = new String[MINUTES.length + 1];
        for (int i = 0; i < MINUTES.length; i++) {
            choices[i] = getString(R.string.minutes, MINUTES[i]);
        }
        choices[MINUTES.length] = getString(R.string.always);
        new AlertDialog.Builder(this)
                .setTitle(app.label)
                .setItems(choices, (dialog, which) -> change(() -> which < MINUTES.length
                        ? source.allowFor(app, MINUTES[which]) : source.setAllowed(app, true)))
                .show();
    }

    private void block(App app) {
        change(() -> source.setAllowed(app, false));
    }

    /** The step returns false when the system refused. */
    private void change(BooleanSupplier step) {
        worker.execute(() -> {
            boolean done = step.getAsBoolean();
            main.post(() -> {
                filter();
                if (!done) {
                    Toast.makeText(this, R.string.failed, Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    private final class Adapter extends BaseAdapter {
        private List<App> shown = new ArrayList<>();

        void show(List<App> apps) {
            shown = apps;
            notifyDataSetChanged();
        }

        @Override
        public int getCount() {
            return shown.size();
        }

        @Override
        public App getItem(int position) {
            return shown.get(position);
        }

        @Override
        public long getItemId(int position) {
            return shown.get(position).uid;
        }

        @Override
        public boolean hasStableIds() {
            return true;
        }

        @Override
        public View getView(int position, View reused, ViewGroup parent) {
            View row = reused != null ? reused
                    : getLayoutInflater().inflate(R.layout.app, parent, false);
            App app = getItem(position);
            IconTile icon = row.findViewById(R.id.icon);
            icon.setLook(app.icon);
            icon.setAlpha(app.allowed ? 1 : 0.45f);
            row.<TextView>findViewById(R.id.label).setText(app.label);
            TextView details = row.findViewById(R.id.details);
            details.setText(!app.allowed ? getString(R.string.blocked)
                    : app.end != 0 ? getString(R.string.until, DateUtils.formatDateTime(
                            FirewallActivity.this, app.end, DateUtils.FORMAT_SHOW_TIME))
                    : app.sent == 0 ? getString(R.string.nothing_sent, Apps.DAYS)
                    : getString(R.string.sent, Apps.DAYS,
                            Formatter.formatShortFileSize(FirewallActivity.this, app.sent)));
            details.setTextColor(getColor(!app.allowed ? R.color.error
                    : app.end != 0 ? R.color.accent : R.color.text_secondary));
            Switch internet = row.findViewById(R.id.internet);
            internet.setEnabled(changeable);
            internet.setChecked(app.allowed);
            return row;
        }
    }
}

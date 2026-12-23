package os.karbyn.home;

import android.app.Activity;
import android.app.ActivityOptions;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.LauncherApps;
import android.graphics.Insets;
import android.icu.text.DateFormat;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.UserHandle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import os.karbyn.icons.AppIcons;

/** The home screen: clock, favourite apps, dock, and the list of all apps. */
public final class HomeActivity extends Activity implements HomeLayout.Listener {
    private static final String TOR = "org.torproject.torbrowser";
    private static final String[] FIRST_APPS = {"org.thoughtcrime.securesms", "network.loki.messenger",
            "org.telegram.messenger.web", "ch.protonmail.android", TOR};
    private static final int MAX_BLUR = 70;

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Adapter adapter = new Adapter();
    private final OnBackInvokedCallback closeList = this::closeList;
    private final LauncherApps.Callback changes = new LauncherApps.Callback() {
        @Override
        public void onPackageRemoved(String name, UserHandle user) {
            load();
        }

        @Override
        public void onPackageAdded(String name, UserHandle user) {
            load();
        }

        @Override
        public void onPackageChanged(String name, UserHandle user) {
            load();
        }

        @Override
        public void onPackagesAvailable(String[] names, UserHandle user, boolean replacing) {
            load();
        }

        @Override
        public void onPackagesUnavailable(String[] names, UserHandle user, boolean replacing) {
            load();
        }
    };

    private final AppView.Actions actions = new AppView.Actions() {
        @Override
        public void onOpen(AppView view) {
            launch(view.app(), view.tile());
        }

        @Override
        public void onHold(AppView view) {
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            showMenu(view);
        }

        @Override
        public void onDrag(AppView view) {
            menu.dismiss();
            dragging.start(view);
            root.settle(false);
        }
    };

    private Look look;
    private LauncherApps launcher;
    private HomeLayout root;
    private View page;
    private View drawer;
    private GridView grid;
    private EditText search;
    private AppGrid favourites;
    private AppGrid dock;
    private DragHandler dragging;
    private PopupMenu menu;
    private List<App> apps = Collections.emptyList();
    private boolean backRegistered;

    @Override
    protected void onCreate(Bundle state) {
        look = new Look(this);
        getTheme().applyStyle(Look.ACCENTS[look.accent()], true);
        super.onCreate(state);
        getWindow().setDecorFitsSystemWindows(false);
        setContentView(R.layout.home);
        launcher = getSystemService(LauncherApps.class);
        root = findViewById(R.id.root);
        page = findViewById(R.id.page);
        drawer = findViewById(R.id.drawer);
        grid = findViewById(R.id.grid);
        search = findViewById(R.id.search);
        favourites = findViewById(R.id.favourites);
        dock = findViewById(R.id.dock);
        favourites.setFactory(this::createView);
        dock.setFactory(this::createView);
        dragging = new DragHandler(root, favourites, dock, findViewById(R.id.remove), this::saveApps);
        root.setUp(this, grid);
        root.setOnLongClickListener(v -> {
            if (!root.isOpen()) {
                LookDialog.show(this, look, this::recreate);
            }
            return true;
        });
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            applyInsets(insets);
            return insets;
        });

        ClockView clock = findViewById(R.id.clock);
        TextView date = findViewById(R.id.date);
        clock.setOnUpdate(() -> date.setText(DateFormat.getInstanceForSkeleton(
                DateFormat.WEEKDAY + DateFormat.MONTH_DAY).format(new Date())));
        clock.setOnClickListener(v -> open(AppIcons.CLOCK));
        date.setOnClickListener(v -> open(AppIcons.CALENDAR));
        clock.update();

        grid.setNumColumns(AppGrid.COLUMNS);
        grid.setAdapter(adapter);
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
        search.setOnEditorActionListener((view, action, event) -> {
            if (action == EditorInfo.IME_ACTION_GO && !adapter.shown.isEmpty()
                    && search.length() > 0) {
                launch(adapter.shown.get(0), search);
            }
            return true;
        });
        launcher.registerCallback(changes, main);
        Dots.setListener(this::updateDots);
        load();
    }

    @Override
    protected void onDestroy() {
        launcher.unregisterCallback(changes);
        Dots.setListener(null);
        worker.shutdown();
        super.onDestroy();
    }

    /** The home button while the home screen is already open. */
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        root.settle(false);
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (root.isOpen()) {
            root.settle(false);
        }
    }

    @Override
    public void onProgress(float progress) {
        float hidden = Math.min(1, progress * 1.7f);
        page.setAlpha(1 - hidden);
        page.setScaleX(1 - 0.07f * progress);
        page.setScaleY(1 - 0.07f * progress);
        page.setVisibility(hidden == 1 ? View.INVISIBLE : View.VISIBLE);
        drawer.setVisibility(progress == 0 ? View.INVISIBLE : View.VISIBLE);
        drawer.setAlpha(Math.max(0, (progress - 0.15f) / 0.85f));
        drawer.setTranslationY((1 - progress) * 0.16f * root.getHeight());
        boolean blur = getWindowManager().isCrossWindowBlurEnabled();
        if (blur) {
            getWindow().setBackgroundBlurRadius(Math.round(MAX_BLUR * progress));
        }
        root.setBackgroundColor(Math.round((blur ? 0.72f : 0.94f) * 255 * progress) << 24
                | getColor(R.color.background) & 0xffffff);
    }

    @Override
    public void onSettled(boolean open) {
        OnBackInvokedDispatcher back = getOnBackInvokedDispatcher();
        if (open && !backRegistered) {
            back.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, closeList);
        } else if (!open && backRegistered) {
            back.unregisterOnBackInvokedCallback(closeList);
        }
        backRegistered = open;
        if (!open) {
            search.setText(null);
            search.clearFocus();
            grid.setSelection(0);
            getSystemService(InputMethodManager.class)
                    .hideSoftInputFromWindow(root.getWindowToken(), 0);
        }
    }

    private void closeList() {
        root.settle(false);
    }

    private void applyInsets(WindowInsets insets) {
        Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
        Insets keyboard = insets.getInsets(WindowInsets.Type.ime());
        page.setPadding(bars.left, bars.top, bars.right, bars.bottom);
        drawer.setPadding(bars.left, bars.top, bars.right, Math.max(bars.bottom, keyboard.bottom));
    }

    private void load() {
        Catalog catalog = new Catalog(this, look.originalIcons());
        worker.execute(() -> {
            List<App> loaded = catalog.load();
            main.post(() -> {
                apps = loaded;
                chooseDefaults();
                placeFirstApps();
                favourites.reset();
                dock.reset();
                favourites.show(find(look.apps(Look.HOME)), -1);
                dock.show(find(look.apps(Look.DOCK)), -1);
                filter();
            });
        });
    }

    /** The first start: our own apps on the page, the everyday ones in the dock. */
    private void chooseDefaults() {
        if (look.apps(Look.DOCK) == null) {
            look.setApps(Look.DOCK, keys(Catalog.find(this, apps, AppIcons.DIAL),
                    Catalog.find(this, apps, AppIcons.SMS), Catalog.find(this, apps, AppIcons.BROWSER),
                    Catalog.find(this, apps, AppIcons.CAMERA), Catalog.find(this, apps, AppIcons.GALLERY)));
        }
        if (look.apps(Look.HOME) == null) {
            look.setApps(Look.HOME, keys(Catalog.find(apps, "os.karbyn.messages"),
                    Catalog.find(apps, "os.karbyn.calls"), Catalog.find(apps, "os.karbyn.notes"),
                    Catalog.find(apps, "os.karbyn.vault"), Catalog.find(apps, "os.karbyn.shield"),
                    Catalog.find(apps, "os.karbyn.firewall"), Catalog.find(apps, "os.karbyn.store"),
                    Catalog.find(this, apps, AppIcons.SETTINGS)));
        }
    }

    /** Karbyn Store installs these on the first day. Each finds its place once. */
    private void placeFirstApps() {
        for (String name : FIRST_APPS) {
            App app = Catalog.find(apps, name);
            if (app == null || look.isPlaced(name)) {
                continue;
            }
            look.setPlaced(name);
            boolean browser = TOR.equals(name);
            String place = browser ? Look.DOCK : Look.HOME;
            List<String> keys = look.apps(place);
            if (!keys.contains(app.key) && keys.size() < (browser ? Look.MAX_DOCK : Look.MAX_HOME)) {
                keys.add(browser ? Math.min(2, keys.size()) : keys.size(), app.key);
                look.setApps(place, keys);
            }
        }
    }

    private static List<String> keys(App... chosen) {
        List<String> keys = new ArrayList<>();
        for (App app : chosen) {
            if (app != null && !keys.contains(app.key)) {
                keys.add(app.key);
            }
        }
        return keys;
    }

    /** Skips apps that are not installed at the moment, for example on a removed card. */
    private List<App> find(List<String> keys) {
        List<App> found = new ArrayList<>();
        for (String key : keys) {
            for (App app : apps) {
                if (app.key.equals(key)) {
                    found.add(app);
                }
            }
        }
        return found;
    }

    private AppView createView(App app, boolean inDock) {
        AppView view = new AppView(this, inDock);
        view.show(app, !inDock && look.labels());
        view.setActions(actions);
        return view;
    }

    /** After dragging. */
    private void saveApps() {
        look.setApps(Look.HOME, keys(favourites.apps().toArray(new App[0])));
        look.setApps(Look.DOCK, keys(dock.apps().toArray(new App[0])));
    }

    private void updateDots() {
        for (ViewGroup group : new ViewGroup[] {favourites, dock, grid}) {
            for (int i = 0; i < group.getChildCount(); i++) {
                ((AppView) group.getChildAt(i)).updateDot();
            }
        }
    }

    private void filter() {
        String query = search.getText().toString();
        List<App> shown = new ArrayList<>();
        for (App app : apps) {
            if (query.trim().isEmpty() || app.matches(query)) {
                shown.add(app);
            }
        }
        adapter.shown = shown;
        adapter.notifyDataSetChanged();
        findViewById(R.id.nothing).setVisibility(
                shown.isEmpty() && !apps.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void launch(App app, View from) {
        ActivityOptions options = ActivityOptions.makeScaleUpAnimation(
                from, 0, 0, from.getWidth(), from.getHeight());
        try {
            launcher.startMainActivity(app.component, app.user, null, options.toBundle());
        } catch (ActivityNotFoundException | SecurityException e) {
            load();
        }
    }

    private void open(Intent intent) {
        App app = Catalog.find(this, apps, intent);
        if (app != null) {
            launch(app, findViewById(R.id.clock));
        }
    }

    private void showMenu(AppView view) {
        App app = view.app();
        menu = new PopupMenu(this, view);
        addToggle(menu, app, Look.HOME, Look.MAX_HOME, R.string.add_home, R.string.remove_home);
        addToggle(menu, app, Look.DOCK, Look.MAX_DOCK, R.string.add_dock, R.string.remove_dock);
        menu.getMenu().add(R.string.app_info).setOnMenuItemClickListener(item -> {
            launcher.startAppDetailsActivity(app.component, app.user, null, null);
            return true;
        });
        menu.getMenu().add(R.string.uninstall).setOnMenuItemClickListener(item -> {
            startActivity(new Intent(Intent.ACTION_DELETE,
                    Uri.fromParts("package", app.component.getPackageName(), null))
                    .putExtra(Intent.EXTRA_USER, app.user));
            return true;
        });
        menu.show();
    }

    private void addToggle(PopupMenu menu, App app, String place, int limit, int add, int remove) {
        List<String> keys = look.apps(place);
        boolean there = keys.contains(app.key);
        menu.getMenu().add(there ? remove : add).setOnMenuItemClickListener(item -> {
            if (there) {
                keys.remove(app.key);
            } else if (keys.size() < limit) {
                keys.add(app.key);
            } else {
                Toast.makeText(this, R.string.no_room, Toast.LENGTH_SHORT).show();
                return true;
            }
            look.setApps(place, keys);
            (place.equals(Look.DOCK) ? dock : favourites).show(find(keys), -1);
            return true;
        });
    }

    private final class Adapter extends BaseAdapter {
        private List<App> shown = Collections.emptyList();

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
            return position;
        }

        @Override
        public View getView(int position, View reused, ViewGroup parent) {
            AppView view = (AppView) reused;
            if (view == null) {
                view = new AppView(HomeActivity.this, false);
                view.setActions(actions);
            }
            view.show(getItem(position), true);
            return view;
        }
    }
}

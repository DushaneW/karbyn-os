package os.karbyn.store;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONException;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.net.HttpURLConnection;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

import os.karbyn.store.core.Version;

/** Downloads, checks and installs, one app after the other on one background thread. */
final class Engine {
    static final int INSTALLING = 101;
    private static final String TAG = "KarbynStore";
    private static final long LARGEST_APK = 1L << 30;

    private static Engine instance;

    private final Context context;
    private final Preferences preferences;
    private final Packages packages;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Set<Runnable> listeners = new HashSet<>();
    private final Set<String> outdated = ConcurrentHashMap.newKeySet();
    private final Map<String, Integer> errors = new ConcurrentHashMap<>();
    private volatile String current;
    private volatile int progress;
    private volatile boolean cancelled;
    private volatile boolean stopped;

    private Engine(Context context) {
        this.context = context;
        preferences = new Preferences(context);
        packages = new Packages(context);
    }

    static synchronized Engine get(Context context) {
        if (instance == null) {
            instance = new Engine(context.getApplicationContext());
        }
        return instance;
    }

    /** Main thread only. Runs after every change. */
    void addListener(Runnable listener) {
        listeners.add(listener);
    }

    void removeListener(Runnable listener) {
        listeners.remove(listener);
    }

    Preferences preferences() {
        return preferences;
    }

    Packages packages() {
        return packages;
    }

    /** The app that is worked on, or null. */
    String current() {
        return current;
    }

    /** Percent of the download, or INSTALLING. */
    int progress() {
        return progress;
    }

    boolean isOutdated(String app) {
        return outdated.contains(app);
    }

    /** A text resource, or null. */
    Integer error(String app) {
        return errors.get(app);
    }

    void want(String app) {
        errors.remove(app);
        preferences.setWanted(app, true);
        changed();
    }

    void cancel(String app) {
        preferences.setWanted(app, false);
        if (app.equals(current)) {
            cancelled = true;
        }
        changed();
    }

    /** The unfinished download is kept and continued later. */
    void stop() {
        stopped = true;
    }

    /** Looks for new versions of installed apps, for the screen. */
    void check() {
        worker.execute(this::findUpdates);
    }

    /** Works until nothing is left. Tells on the main thread whether something has to be repeated. */
    void work(boolean update, Consumer<Boolean> done) {
        worker.execute(() -> {
            stopped = false;
            if (update && preferences.isAutomatic()) {
                findUpdates();
                for (String app : outdated) {
                    preferences.setWanted(app, true);
                }
            }
            boolean repeat = false;
            for (Catalog.Entry entry : Catalog.ENTRIES) {
                if (preferences.wanted().contains(entry.app)) {
                    repeat |= stopped || !install(entry, update);
                }
            }
            boolean incomplete = repeat;
            main.post(() -> done.accept(incomplete));
        });
    }

    private void findUpdates() {
        for (Catalog.Entry entry : Catalog.ENTRIES) {
            PackageInfo installed = packages.installed(entry);
            if (installed == null || !Packages.isGenuine(installed, entry)) {
                outdated.remove(entry.app);
                continue;
            }
            try {
                if (isCurrent(installed, entry, entry.source.latest())) {
                    outdated.remove(entry.app);
                } else {
                    outdated.add(entry.app);
                }
            } catch (IOException | JSONException e) {
                Log.w(TAG, entry.name + ": cannot look for updates, " + e.getMessage());
            }
        }
        changed();
    }

    private boolean isCurrent(PackageInfo installed, Catalog.Entry entry, Release release) {
        return release.id.equals(preferences.installed(entry.app))
                || release.version != null && Version.isSame(installed.versionName, release.version);
    }

    /** Returns false when it is worth another try. */
    private boolean install(Catalog.Entry entry, boolean gentle) {
        current = entry.app;
        progress = 0;
        cancelled = false;
        changed();
        File file = new File(context.getCacheDir(), entry.app + ".apk");
        try {
            Release release = entry.source.latest();
            PackageInfo installed = packages.installed(entry);
            if (installed == null || !isCurrent(installed, entry, release)) {
                download(entry, release, file);
                PackageInfo offered = packages.check(file, entry);
                if (installed == null
                        || offered.getLongVersionCode() > installed.getLongVersionCode()) {
                    setProgress(INSTALLING);
                    if (!packages.install(file, entry, gentle && installed != null)) {
                        // In use all the time. The file stays for the next try.
                        return false;
                    }
                }
            }
            preferences.setInstalled(entry.app, release.id);
            finish(entry, file);
            return true;
        } catch (Rejected e) {
            Log.e(TAG, entry.name + ": " + e.getMessage());
            errors.put(entry.app, e.reason);
            finish(entry, file);
            return true;
        } catch (InterruptedIOException e) {
            if (cancelled || stopped) {
                return cancelled;
            }
            errors.put(entry.app, R.string.no_connection);
            return false;
        } catch (IOException | JSONException e) {
            Log.w(TAG, entry.name + ": " + e.getMessage());
            errors.put(entry.app, R.string.no_connection);
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } finally {
            current = null;
            changed();
        }
    }

    private void finish(Catalog.Entry entry, File file) {
        if (!file.delete() && file.exists()) {
            Log.w(TAG, "cannot delete " + file.getName());
        }
        preferences.setWanted(entry.app, false);
        outdated.remove(entry.app);
    }

    private void download(Catalog.Entry entry, Release release, File file)
            throws IOException, Rejected {
        // The last byte again: servers refuse to send nothing when the file is already complete.
        long have = release.id.equals(preferences.partial(entry.app))
                ? Math.max(0, file.length() - 1) : 0;
        HttpURLConnection connection = Web.open(release.url, "GET", have);
        try (InputStream input = connection.getInputStream()) {
            if (!Web.isPartial(connection)) {
                have = 0;
            }
            long left = connection.getContentLengthLong();
            if (left <= 0 || left > LARGEST_APK) {
                throw new IOException("unexpected size: " + left);
            }
            // The system copies the file and unpacks parts of it.
            if (context.getCacheDir().getUsableSpace() < 3 * left) {
                throw new Rejected(R.string.no_space, "not enough space");
            }
            preferences.setPartial(entry.app, release.id);
            try (FileOutputStream output = new FileOutputStream(file, true)) {
                output.getChannel().truncate(have);
                copy(input, output, have, have + left);
            }
        } finally {
            connection.disconnect();
        }
    }

    private void copy(InputStream input, FileOutputStream output, long have, long size)
            throws IOException {
        byte[] buffer = new byte[1 << 16];
        for (int read = input.read(buffer); read >= 0; read = input.read(buffer)) {
            if (cancelled || stopped) {
                throw new InterruptedIOException("stopped");
            }
            have += read;
            if (have > size) {
                throw new IOException("more data than announced");
            }
            output.write(buffer, 0, read);
            setProgress((int) (100 * have / size));
        }
        if (have < size) {
            throw new IOException("connection lost");
        }
    }

    private void setProgress(int progress) {
        if (progress != this.progress) {
            this.progress = progress;
            changed();
        }
    }

    private void changed() {
        main.post(() -> {
            for (Runnable listener : new HashSet<>(listeners)) {
                listener.run();
            }
        });
    }
}

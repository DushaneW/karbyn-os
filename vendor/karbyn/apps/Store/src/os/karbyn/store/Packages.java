package os.karbyn.store;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.IntentSender;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.FileUtils;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/** Checks and installs APKs. */
final class Packages {
    private static final int PATIENCE_MINUTES = 8;
    private static final long GENTLE_MILLIS = 5 * 60 * 1000;

    private final Context context;
    private final PackageManager packages;

    Packages(Context context) {
        this.context = context;
        packages = context.getPackageManager();
    }

    /** Null when the app is not installed. */
    PackageInfo installed(Catalog.Entry entry) {
        try {
            return packages.getPackageInfo(entry.app, PackageManager.GET_SIGNING_CERTIFICATES);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    /** False for the same app from somebody else, for example with the key of Google Play. */
    static boolean isGenuine(PackageInfo app, Catalog.Entry entry) {
        if (!entry.app.equals(app.packageName) || app.signingInfo == null
                || app.signingInfo.hasMultipleSigners()) {
            return false;
        }
        Signature[] signers = app.signingInfo.getApkContentsSigners();
        return signers != null && signers.length == 1 && entry.signers.contains(sha256(signers[0]));
    }

    PackageInfo check(File apk, Catalog.Entry entry) throws Rejected {
        PackageInfo app = packages.getPackageArchiveInfo(apk.getPath(),
                PackageManager.GET_SIGNING_CERTIFICATES);
        if (app == null || !isGenuine(app, entry)) {
            throw new Rejected(R.string.not_genuine, "wrong file or signature");
        }
        return app;
    }

    /**
     * Waits until the system is done. An update ends the app, which would cut off a call. A gentle
     * one waits until nobody uses the app.
     *
     * @return false when that did not happen in time
     */
    boolean install(File apk, Catalog.Entry entry, boolean gentle)
            throws IOException, InterruptedException, Rejected {
        PackageInstaller installer = packages.getPackageInstaller();
        PackageInstaller.SessionParams options =
                new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        options.setAppPackageName(entry.app);
        options.setSize(apk.length());
        options.setInstallReason(PackageManager.INSTALL_REASON_USER);
        options.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
        int id = installer.createSession(options);
        try (PackageInstaller.Session session = installer.openSession(id)) {
            try (InputStream input = new FileInputStream(apk);
                    OutputStream output = session.openWrite("base.apk", 0, apk.length())) {
                FileUtils.copy(input, output);
                session.fsync(output);
            }
            if (commit(installer, session, id, gentle)) {
                return true;
            }
            installer.abandonSession(id);
            return false;
        } catch (IOException | InterruptedException | Rejected | RuntimeException e) {
            try {
                installer.abandonSession(id);
            } catch (SecurityException gone) {
                // The system has already ended it.
            }
            throw e;
        }
    }

    private boolean commit(PackageInstaller installer, PackageInstaller.Session session, int id,
            boolean gentle) throws InterruptedException, Rejected {
        BlockingQueue<Intent> results = new LinkedBlockingQueue<>();
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context unused, Intent result) {
                results.add(result);
            }
        };
        String action = "os.karbyn.store.INSTALLED." + id;
        context.registerReceiver(receiver, new IntentFilter(action), Context.RECEIVER_NOT_EXPORTED);
        try {
            // The system adds the result, so the intent cannot be immutable.
            IntentSender sender = PendingIntent.getBroadcast(context, id,
                    new Intent(action).setPackage(context.getPackageName()),
                    PendingIntent.FLAG_MUTABLE).getIntentSender();
            if (gentle) {
                installer.commitSessionAfterInstallConstraintsAreMet(id, sender,
                        PackageInstaller.InstallConstraints.GENTLE_UPDATE, GENTLE_MILLIS);
            } else {
                session.commit(sender);
            }
            Intent result = results.poll(PATIENCE_MINUTES, TimeUnit.MINUTES);
            int status = result == null ? PackageInstaller.STATUS_FAILURE
                    : result.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            if (status == PackageInstaller.STATUS_FAILURE_TIMEOUT) {
                return false;
            }
            if (status != PackageInstaller.STATUS_SUCCESS) {
                throw new Rejected(R.string.not_installed, "status " + status + " " + (result == null
                        ? "" : result.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)));
            }
            return true;
        } finally {
            context.unregisterReceiver(receiver);
        }
    }

    private static String sha256(Signature certificate) {
        try {
            StringBuilder text = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-256").digest(certificate.toByteArray())) {
                text.append(String.format("%02x", b));
            }
            return text.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }
}

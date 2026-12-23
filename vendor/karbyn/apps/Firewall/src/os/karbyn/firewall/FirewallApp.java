package os.karbyn.firewall;

import android.app.Application;

/** The system keeps this process running because the app is persistent. */
public final class FirewallApp extends Application {
    private static Runnable listener = () -> { };

    @Override
    public void onCreate() {
        super.onCreate();
        new TimedAccess(this).restore();
        new NewApps().register(this);
    }

    /** Main thread only. One screen at a time can listen for changes made in the background. */
    static void setListener(Runnable listener) {
        FirewallApp.listener = listener;
    }

    static void changed() {
        listener.run();
    }
}

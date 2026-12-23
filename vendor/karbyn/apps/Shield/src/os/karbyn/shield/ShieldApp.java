package os.karbyn.shield;

import android.app.Application;

/** Runs from the first unlock on: the system keeps this process alive because it is persistent. */
public final class ShieldApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        new Tripwires(this).start();
    }
}

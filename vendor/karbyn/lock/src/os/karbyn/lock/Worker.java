package os.karbyn.lock;

import android.os.Handler;
import android.os.Looper;
import android.os.Process;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

/** One background thread for all work with the data of an app. For use on the main thread. */
public final class Worker {
    private final ExecutorService thread = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable end = this::end;
    /** Steps whose result was not delivered yet. */
    private int running;

    /** Runs the step in the background, and what it returns on the main thread. */
    public void run(Supplier<Runnable> step) {
        running++;
        thread.execute(() -> {
            Runnable result = step.get();
            main.post(() -> {
                running--;
                if (result != null) {
                    result.run();
                }
            });
        });
    }

    public void endProcessWhenIdle() {
        main.removeCallbacks(end);
        main.postDelayed(end, 100);
    }

    public void cancelEnd() {
        main.removeCallbacks(end);
    }

    private void end() {
        if (running > 0) {
            endProcessWhenIdle();
        } else {
            Process.killProcess(Process.myPid());
        }
    }
}

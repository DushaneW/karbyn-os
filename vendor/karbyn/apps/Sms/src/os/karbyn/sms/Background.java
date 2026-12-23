package os.karbyn.sms;

import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** One thread for everything that touches the stored messages. */
final class Background {
    private static final ExecutorService THREAD = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private Background() {}

    static void run(Runnable step) {
        THREAD.execute(step);
    }

    /** The result arrives on the main thread. */
    static <T> void run(Supplier<T> step, Consumer<T> result) {
        THREAD.execute(() -> {
            T value = step.get();
            MAIN.post(() -> result.accept(value));
        });
    }
}

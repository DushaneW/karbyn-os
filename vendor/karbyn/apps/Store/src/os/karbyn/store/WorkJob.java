package os.karbyn.store;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/** Lets the engine work while the app is closed. */
public final class WorkJob extends JobService {
    private static final int FIRST_DAY = 1;
    private static final int DAILY = 2;
    private static final int BY_HAND = 3;
    private static final String CHANNEL = "work";
    private static final long DAY_MILLIS = 24L * 60 * 60 * 1000;
    private static final long GUESSED_BYTES = 150L << 20;

    private Engine engine;
    private Runnable listener;
    private int shown = -1;

    /** Waits for a network without a data limit. */
    static void onFirstDay(Context context) {
        schedule(context, job(context, FIRST_DAY)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
                .setPersisted(true));
    }

    static void everyDay(Context context) {
        if (context.getSystemService(JobScheduler.class).getPendingJob(DAILY) == null) {
            schedule(context, job(context, DAILY)
                    .setPeriodic(DAY_MILLIS)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
                    .setRequiresBatteryNotLow(true)
                    .setPersisted(true));
        }
    }

    /** Starts at once, on any network. Only possible while the app is on the screen. */
    static void now(Context context) {
        schedule(context, job(context, BY_HAND)
                .setUserInitiated(true)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setEstimatedNetworkBytes(GUESSED_BYTES, 0));
    }

    private static JobInfo.Builder job(Context context, int id) {
        return new JobInfo.Builder(id, new ComponentName(context, WorkJob.class));
    }

    private static void schedule(Context context, JobInfo.Builder job) {
        int result = context.getSystemService(JobScheduler.class).schedule(job.build());
        if (result != JobScheduler.RESULT_SUCCESS) {
            Log.e("KarbynStore", "the system refused a job");
        }
    }

    @Override
    public boolean onStartJob(JobParameters job) {
        engine = Engine.get(this);
        listener = () -> show(job);
        engine.addListener(listener);
        if (job.isUserInitiatedJob()) {
            show(job);
        }
        engine.work(job.getJobId() == DAILY, repeat -> {
            engine.removeListener(listener);
            // A job started by hand ends here. Its app shows the error and a button.
            if (repeat && job.isUserInitiatedJob()) {
                onFirstDay(this);
            }
            jobFinished(job, repeat && !job.isUserInitiatedJob());
        });
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters job) {
        engine.removeListener(listener);
        engine.stop();
        return true;
    }

    private void show(JobParameters job) {
        String app = engine.current();
        int progress = app == null ? 0 : engine.progress();
        // The system drops notifications that change too often.
        if (progress == shown || app != null && progress % 5 != 0 && progress != Engine.INSTALLING) {
            return;
        }
        shown = progress;
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL,
                getString(R.string.installing_apps), NotificationManager.IMPORTANCE_LOW));
        Catalog.Entry entry = app == null ? null : Catalog.find(app);
        setNotification(job, 1, new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.icon_store)
                .setColor(getColor(R.color.accent))
                .setContentTitle(entry == null ? getString(R.string.installing_apps) : entry.name)
                .setContentText(entry == null ? null : StoreActivity.progress(this, progress))
                .setProgress(100, Math.min(progress, 100), progress == 0 || progress > 100)
                .setContentIntent(PendingIntent.getActivity(this, 0,
                        new Intent(this, StoreActivity.class), PendingIntent.FLAG_IMMUTABLE))
                .setOnlyAlertOnce(true)
                .build(), JOB_END_NOTIFICATION_POLICY_REMOVE);
    }
}

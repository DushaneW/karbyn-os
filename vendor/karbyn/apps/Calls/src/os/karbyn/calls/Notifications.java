package os.karbyn.calls;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Person;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.RingtoneManager;

final class Notifications {
    static final int ONGOING = 1;
    private static final int RINGING = 2;
    private static final int MISSED = 3;
    private static final String RINGING_CHANNEL = "ringing";
    private static final String QUIET_CHANNEL = "calls";
    private static final long RING_MILLIS = 45000;

    private Notifications() {}

    static void ring(Context context, String name, byte[] invite) {
        createChannels(context);
        // One object for both uses: creating it again would cancel the first.
        PendingIntent open = activity(context, CallActivity.incoming(context, name, invite));
        Intent answer = CallActivity.incoming(context, name, invite).setAction(CallActivity.ANSWER);
        Notification notification = new Notification.Builder(context, RINGING_CHANNEL)
                .setSmallIcon(R.drawable.call)
                .setColor(context.getColor(R.color.accent))
                .setCategory(Notification.CATEGORY_CALL)
                .setContentText(context.getString(R.string.incoming))
                .setStyle(Notification.CallStyle.forIncomingCall(person(name),
                        ringing(context, RingingReceiver.DECLINE, name, invite),
                        activity(context, answer)))
                .setFullScreenIntent(open, true)
                .setContentIntent(open)
                .setDeleteIntent(ringing(context, RingingReceiver.MISSED, name, invite))
                .setTimeoutAfter(RING_MILLIS)
                .setOngoing(true)
                .build();
        notification.flags |= Notification.FLAG_INSISTENT;
        manager(context).notify(RINGING, notification);
    }

    /** Also when the call was answered or declined in the activity. */
    static void stopRinging(Context context) {
        manager(context).cancel(RINGING);
    }

    static boolean isRinging(Context context) {
        for (android.service.notification.StatusBarNotification shown
                : manager(context).getActiveNotifications()) {
            if (shown.getId() == RINGING) {
                return true;
            }
        }
        return false;
    }

    static void showMissed(Context context, String name) {
        createChannels(context);
        manager(context).notify(name, MISSED, missed(context)
                .setContentTitle(name)
                .setContentText(context.getString(R.string.missed))
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setPublicVersion(missed(context)
                        .setContentTitle(context.getString(R.string.missed)).build())
                .build());
    }

    private static Notification.Builder missed(Context context) {
        return new Notification.Builder(context, QUIET_CHANNEL)
                .setSmallIcon(R.drawable.call)
                .setColor(context.getColor(R.color.accent))
                .setCategory(Notification.CATEGORY_MISSED_CALL);
    }

    static Notification ongoing(Context context, String name) {
        createChannels(context);
        Intent hangUp = new Intent(context, CallService.class).setAction(CallService.HANG_UP);
        return new Notification.Builder(context, QUIET_CHANNEL)
                .setSmallIcon(R.drawable.call)
                .setColor(context.getColor(R.color.accent))
                .setCategory(Notification.CATEGORY_CALL)
                .setStyle(Notification.CallStyle.forOngoingCall(person(name),
                        PendingIntent.getService(context, 0, hangUp, PendingIntent.FLAG_IMMUTABLE)))
                .setContentIntent(activity(context, new Intent(context, CallActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)))
                .setOngoing(true)
                .build();
    }

    private static Person person(String name) {
        return new Person.Builder().setName(name).setImportant(true).build();
    }

    private static PendingIntent activity(Context context, Intent intent) {
        return PendingIntent.getActivity(context, 0, intent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_CANCEL_CURRENT);
    }

    private static PendingIntent ringing(Context context, String action, String name, byte[] invite) {
        Intent intent = new Intent(context, RingingReceiver.class).setAction(action)
                .putExtra(CallActivity.NAME, name).putExtra(CallActivity.INVITE, invite);
        return PendingIntent.getBroadcast(context, 0, intent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_CANCEL_CURRENT);
    }

    private static void createChannels(Context context) {
        NotificationChannel ringing = new NotificationChannel(RINGING_CHANNEL,
                context.getString(R.string.incoming), NotificationManager.IMPORTANCE_HIGH);
        ringing.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
                new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).build());
        ringing.enableVibration(true);
        manager(context).createNotificationChannel(ringing);
        manager(context).createNotificationChannel(new NotificationChannel(QUIET_CHANNEL,
                context.getString(R.string.app_name), NotificationManager.IMPORTANCE_LOW));
    }

    private static NotificationManager manager(Context context) {
        return context.getSystemService(NotificationManager.class);
    }
}

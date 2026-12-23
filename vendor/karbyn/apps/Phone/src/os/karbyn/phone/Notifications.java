package os.karbyn.phone;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Person;
import android.content.Context;
import android.content.Intent;
import android.telecom.Call;

/** Shows the running call. Android itself plays the ringtone and reports missed calls. */
final class Notifications {
    private static final String RINGING = "ringing";
    private static final String ONGOING = "ongoing";
    private static final int ID = 1;

    private Notifications() {}

    static void update(Context context, Call call) {
        int state = call == null ? Call.STATE_DISCONNECTED : call.getDetails().getState();
        if (state == Call.STATE_DISCONNECTED || state == Call.STATE_DISCONNECTING) {
            clear(context);
            return;
        }
        boolean ringing = state == Call.STATE_RINGING;
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        NotificationChannel channel = new NotificationChannel(ringing ? RINGING : ONGOING,
                context.getString(ringing ? R.string.incoming_call : R.string.app_name),
                ringing ? NotificationManager.IMPORTANCE_HIGH : NotificationManager.IMPORTANCE_LOW);
        channel.setSound(null, null);
        manager.createNotificationChannel(channel);

        PendingIntent screen = PendingIntent.getActivity(context, 0,
                new Intent(context, CallActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Person caller = new Person.Builder().setName(Caller.title(context, call)).setImportant(true).build();
        PendingIntent end = action(context, ActionReceiver.END);
        Notification.Builder builder = new Notification.Builder(context, ringing ? RINGING : ONGOING)
                .setSmallIcon(R.drawable.icon_phone)
                .setColor(context.getColor(R.color.accent))
                .setCategory(Notification.CATEGORY_CALL)
                .setContentIntent(screen)
                // Also makes the call styles below possible, which need a foreground service without it.
                .setFullScreenIntent(screen, ringing)
                .setOngoing(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setStyle(ringing
                        ? Notification.CallStyle.forIncomingCall(caller, end, action(context, ActionReceiver.ANSWER))
                        : Notification.CallStyle.forOngoingCall(caller, end));
        manager.notify(ID, builder.build());
    }

    static void clear(Context context) {
        context.getSystemService(NotificationManager.class).cancel(ID);
    }

    private static PendingIntent action(Context context, String action) {
        return PendingIntent.getBroadcast(context, 0,
                new Intent(context, ActionReceiver.class).setAction(action), PendingIntent.FLAG_IMMUTABLE);
    }
}

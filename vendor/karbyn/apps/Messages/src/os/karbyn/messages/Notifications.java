package os.karbyn.messages;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

/** Says who wrote, never what. The lock screen does not even show who. */
final class Notifications {
    private static final String CHANNEL = "messages";

    private Notifications() {}

    static void show(Context context, Contact contact) {
        if (ChatActivity.isVisible(contact.id)) {
            return;
        }
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL,
                context.getString(R.string.app_name), NotificationManager.IMPORTANCE_HIGH));
        Intent chat = ChatActivity.intent(context, contact.id)
                .setAction(Long.toString(contact.id))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        Notification.Builder locked = builder(context);
        manager.notify(id(contact.id), builder(context)
                .setContentTitle(contact.name)
                .setContentText(context.getString(R.string.new_message))
                .setContentIntent(PendingIntent.getActivity(
                        context, 0, chat, PendingIntent.FLAG_IMMUTABLE))
                .setAutoCancel(true)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setPublicVersion(locked.setContentTitle(
                        context.getString(R.string.new_message)).build())
                .build());
    }

    static void cancel(Context context, long contact) {
        context.getSystemService(NotificationManager.class).cancel(id(contact));
    }

    private static Notification.Builder builder(Context context) {
        return new Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.notification)
                .setColor(context.getColor(R.color.accent));
    }

    private static int id(long contact) {
        return (int) contact;
    }
}

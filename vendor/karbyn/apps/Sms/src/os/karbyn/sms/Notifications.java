package os.karbyn.sms;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.telephony.PhoneNumberUtils;

import os.karbyn.people.People;

/** On the lock screen only that there is a new SMS, not from whom. */
final class Notifications {
    private static final String CHANNEL = "sms";

    private Notifications() {}

    static void show(Context context, String number, String text) {
        if (ChatActivity.isVisible(number)) {
            return;
        }
        String name = People.nameOf(context, number);
        Intent chat = ChatActivity.intent(context, number)
                .setAction(number).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        post(context, id(number), builder(context)
                .setContentTitle(name == null ? number : name)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(PendingIntent.getActivity(
                        context, 0, chat, PendingIntent.FLAG_IMMUTABLE)));
    }

    static void showPicture(Context context) {
        post(context, 0, builder(context)
                .setContentTitle(context.getString(R.string.picture))
                .setContentText(context.getString(R.string.picture_text))
                .setStyle(new Notification.BigTextStyle().bigText(context.getString(R.string.picture_text))));
    }

    static void cancel(Context context, String number) {
        context.getSystemService(NotificationManager.class).cancel(id(number));
    }

    private static void post(Context context, int id, Notification.Builder notification) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL,
                context.getString(R.string.app_name), NotificationManager.IMPORTANCE_HIGH));
        manager.notify(id, notification
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setPublicVersion(builder(context)
                        .setContentTitle(context.getString(R.string.new_sms)).build())
                .setAutoCancel(true)
                .build());
    }

    private static Notification.Builder builder(Context context) {
        return new Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.icon_messages)
                .setColor(context.getColor(R.color.accent));
    }

    private static int id(String number) {
        return PhoneNumberUtils.normalizeNumber(number).hashCode();
    }
}

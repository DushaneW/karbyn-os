package os.karbyn.messages;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.telephony.SmsManager;

import java.util.ArrayList;
import java.util.Collections;

final class SmsSender {
    private SmsSender() {}

    /** The result arrives in SentReceiver, unless the message id is 0. */
    static void send(Context context, String number, String sms, long message) {
        SmsManager manager = context.getSystemService(SmsManager.class);
        ArrayList<String> parts = manager.divideMessage(sms);
        ArrayList<PendingIntent> results = null;
        if (message != 0) {
            Intent intent = new Intent(context, SentReceiver.class)
                    .setAction(Long.toString(message))
                    .putExtra(SentReceiver.MESSAGE, message);
            results = new ArrayList<>(Collections.nCopies(parts.size(), PendingIntent.getBroadcast(
                    context, 0, intent, PendingIntent.FLAG_IMMUTABLE)));
        }
        try {
            manager.sendMultipartTextMessage(number, null, parts, results, null);
        } catch (SecurityException e) {
            // The permission was revoked in the system settings.
            if (message != 0) {
                Repository.get(context).setSendResult(message, false, () -> { });
            }
        }
    }
}

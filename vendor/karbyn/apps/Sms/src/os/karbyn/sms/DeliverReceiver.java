package os.karbyn.sms;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Telephony;
import android.telephony.SmsMessage;

/** Stores new SMS. Android sends this only to the default SMS app. */
public final class DeliverReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Telephony.Sms.Intents.SMS_DELIVER_ACTION.equals(intent.getAction())) {
            return;
        }
        SmsMessage[] parts = Telephony.Sms.Intents.getMessagesFromIntent(intent);
        if (parts == null || parts.length == 0 || parts[0] == null) {
            return;
        }
        StringBuilder text = new StringBuilder();
        for (SmsMessage part : parts) {
            if (part != null && part.getMessageBody() != null) {
                text.append(part.getMessageBody());
            }
        }
        String number = parts[0].getOriginatingAddress();
        long sent = parts[0].getTimestampMillis();
        if (number == null) {
            return;
        }
        PendingResult pending = goAsync();
        Background.run(() -> {
            Store.saveReceived(context, number, text.toString(), sent);
            if (!Store.isEncrypted(text.toString())) {
                Notifications.show(context, number, text.toString());
            }
            pending.finish();
        });
    }
}

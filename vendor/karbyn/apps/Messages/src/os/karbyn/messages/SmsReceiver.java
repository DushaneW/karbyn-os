package os.karbyn.messages;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Telephony;
import android.telephony.SmsMessage;

import os.karbyn.lock.LockedApp;
import os.karbyn.messages.protocol.Messenger;

/** Picks out encrypted SMS. All others belong to the normal SMS app. */
public final class SmsReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(intent.getAction())) {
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
        String sender = parts[0].getOriginatingAddress();
        if (sender == null || !Messenger.isEncrypted(text.toString())) {
            return;
        }
        PendingResult pending = goAsync();
        Repository.get(context).receive(sender, text.toString(), news -> {
            if (news != null && news.call != null) {
                CallsApp.ring(context, news.contact.name, news.call);
            } else if (news != null) {
                Notifications.show(context, news.contact);
            }
            pending.finish();
            // The text was readable in memory for a moment.
            LockedApp.of(context).lockIfHidden();
        });
    }
}

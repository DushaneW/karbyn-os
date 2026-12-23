package os.karbyn.sms;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

/** Records whether an SMS left the phone. */
public final class SentReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Uri row = intent.getData();
        boolean sent = getResultCode() == Activity.RESULT_OK;
        PendingResult pending = goAsync();
        Background.run(() -> {
            Store.setSendResult(context, row, sent);
            pending.finish();
        });
    }
}

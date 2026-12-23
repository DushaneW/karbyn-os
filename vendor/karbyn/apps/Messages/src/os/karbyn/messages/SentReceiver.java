package os.karbyn.messages;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Records whether the phone handed an SMS over to the network. */
public final class SentReceiver extends BroadcastReceiver {
    static final String MESSAGE = "message";

    @Override
    public void onReceive(Context context, Intent intent) {
        // goAsync() takes the result code away from this receiver.
        boolean sent = getResultCode() == Activity.RESULT_OK;
        PendingResult pending = goAsync();
        Repository.get(context).setSendResult(
                intent.getLongExtra(MESSAGE, 0), sent, pending::finish);
    }
}

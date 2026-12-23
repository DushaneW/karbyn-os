package os.karbyn.phone;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.telecom.Call;

/** The buttons of the notification. */
public final class ActionReceiver extends BroadcastReceiver {
    static final String ANSWER = "os.karbyn.phone.ANSWER";
    static final String END = "os.karbyn.phone.END";

    @Override
    public void onReceive(Context context, Intent intent) {
        CallService service = CallService.current();
        Call call = service == null ? null : service.first();
        if (call == null) {
            return;
        }
        if (ANSWER.equals(intent.getAction())) {
            CallService.answer(call);
            context.startActivity(new Intent(context, CallActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } else {
            CallService.end(call);
        }
    }
}

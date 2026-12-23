package os.karbyn.sms;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Says that a picture message has arrived. Decoding MMS from strangers is a risk of its own. */
public final class PictureReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Notifications.showPicture(context);
    }
}

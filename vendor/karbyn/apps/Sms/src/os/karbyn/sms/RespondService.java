package os.karbyn.sms;

import android.app.Service;
import android.content.Intent;
import android.net.Uri;
import android.os.IBinder;

/** Answers a declined call with a text. */
public final class RespondService extends Service {
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int id) {
        Uri target = intent == null ? null : intent.getData();
        String text = intent == null ? null : intent.getStringExtra(Intent.EXTRA_TEXT);
        String number = target == null ? null : ChatActivity.number(target);
        if (number == null || text == null || text.isEmpty()) {
            stopSelf(id);
            return START_NOT_STICKY;
        }
        Background.run(() -> {
            Store.send(getApplicationContext(), number, text);
            return true;
        }, done -> stopSelf(id));
        return START_NOT_STICKY;
    }
}

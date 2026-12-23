package os.karbyn.calls;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import os.karbyn.calls.core.Invite;

/** Gets decrypted invites from the Messages app. Only apps with our key can send them. */
public final class IncomingReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        byte[] data = intent.getByteArrayExtra(CallActivity.INVITE);
        String name = intent.getStringExtra(CallActivity.NAME);
        Invite invite = data == null ? null : Invite.decode(data);
        if (invite == null || name == null) {
            return;
        }
        if (!invite.isCurrent(System.currentTimeMillis()) || CallService.current() != null) {
            Notifications.showMissed(context, name);
        } else {
            Notifications.ring(context, name, data);
        }
    }
}

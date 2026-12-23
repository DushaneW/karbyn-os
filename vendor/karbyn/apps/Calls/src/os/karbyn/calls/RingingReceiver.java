package os.karbyn.calls;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;

import java.security.GeneralSecurityException;

import os.karbyn.calls.core.CallSession;
import os.karbyn.calls.core.Invite;

/** Handles calls that are not answered. */
public final class RingingReceiver extends BroadcastReceiver {
    static final String DECLINE = "decline";
    static final String MISSED = "missed";
    /** Android allows a receiver ten seconds. */
    private static final long DECLINE_MILLIS = 8000;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (MISSED.equals(intent.getAction())) {
            Notifications.showMissed(context, intent.getStringExtra(CallActivity.NAME));
            return;
        }
        Notifications.stopRinging(context);
        Invite invite = Invite.decode(intent.getByteArrayExtra(CallActivity.INVITE));
        if (invite == null || !new Settings(context).uses(invite.relay)) {
            // The caller chooses the relay. One we do not know could be there to collect addresses.
            return;
        }
        PendingResult pending = goAsync();
        try {
            CallSession session = new CallSession(invite, new CallSession.Listener() {
                @Override
                public void onConnected() {}

                @Override
                public void onPeerJoined() {}

                @Override
                public void onPeerLeft() {}

                @Override
                public void onFailed() {}
            });
            session.decline();
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                session.close();
                pending.finish();
            }, DECLINE_MILLIS);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}

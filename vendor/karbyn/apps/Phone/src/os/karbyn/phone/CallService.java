package os.karbyn.phone;

import android.content.Intent;
import android.os.PowerManager;
import android.telecom.Call;
import android.telecom.CallAudioState;
import android.telecom.InCallService;
import android.telecom.VideoProfile;

/** Android binds to this while there are calls. Main thread only. */
public final class CallService extends InCallService {
    private static CallService current;
    private static Runnable listener = () -> { };

    private final Call.Callback changes = new Call.Callback() {
        @Override
        public void onStateChanged(Call call, int state) {
            changed();
        }

        @Override
        public void onDetailsChanged(Call call, Call.Details details) {
            changed();
        }
    };
    private PowerManager.WakeLock nearEar;

    /** Null when there is no call. */
    static CallService current() {
        return current;
    }

    static void setListener(Runnable changed) {
        listener = changed;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        current = this;
        nearEar = getSystemService(PowerManager.class)
                .newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "karbyn:phone");
        nearEar.setReferenceCounted(false);
    }

    @Override
    public void onDestroy() {
        nearEar.release();
        Notifications.clear(this);
        current = null;
        listener.run();
        super.onDestroy();
    }

    @Override
    public void onCallAdded(Call call) {
        call.registerCallback(changes);
        if (call.getDetails().getState() != Call.STATE_RINGING) {
            startActivity(new Intent(this, CallActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }
        changed();
    }

    @Override
    public void onCallRemoved(Call call) {
        call.unregisterCallback(changes);
        changed();
    }

    @Override
    public void onCallAudioStateChanged(CallAudioState state) {
        changed();
    }

    /** The system asks for this when the running call is tapped somewhere. */
    @Override
    public void onBringToForeground(boolean showDialpad) {
        startActivity(new Intent(this, CallActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    /** The call that needs attention first, or null. */
    Call first() {
        Call best = null;
        for (Call call : getCalls()) {
            if (call.getParent() == null && (best == null || rank(call) < rank(best))) {
                best = call;
            }
        }
        return best;
    }

    /** A second call that is waiting, or null. */
    Call other() {
        Call first = first();
        for (Call call : getCalls()) {
            if (call != first && call.getParent() == null && rank(call) < 4) {
                return call;
            }
        }
        return null;
    }

    static void answer(Call call) {
        call.answer(VideoProfile.STATE_AUDIO_ONLY);
    }

    /** Declines a ringing call and ends any other. */
    static void end(Call call) {
        if (call.getDetails().getState() == Call.STATE_RINGING) {
            call.reject(false, null);
        } else {
            call.disconnect();
        }
    }

    boolean isOnSpeaker() {
        return getCallAudioState() != null
                && getCallAudioState().getRoute() == CallAudioState.ROUTE_SPEAKER;
    }

    void toggleSpeaker() {
        setAudioRoute(isOnSpeaker() ? CallAudioState.ROUTE_WIRED_OR_EARPIECE : CallAudioState.ROUTE_SPEAKER);
    }

    boolean isMuted() {
        return getCallAudioState() != null && getCallAudioState().isMuted();
    }

    private static int rank(Call call) {
        switch (call.getDetails().getState()) {
            case Call.STATE_RINGING:
                return 0;
            case Call.STATE_ACTIVE:
            case Call.STATE_CONNECTING:
            case Call.STATE_DIALING:
            case Call.STATE_SELECT_PHONE_ACCOUNT:
                return 1;
            case Call.STATE_HOLDING:
                return 2;
            default:
                return 4;
        }
    }

    private void changed() {
        Call call = first();
        int state = call == null ? Call.STATE_DISCONNECTED : call.getDetails().getState();
        // Off at the ear, so that a cheek does not press anything.
        boolean talking = state == Call.STATE_ACTIVE || state == Call.STATE_DIALING;
        if (talking && !isOnSpeaker()) {
            nearEar.acquire();
        } else {
            nearEar.release();
        }
        Notifications.update(this, call);
        listener.run();
    }
}

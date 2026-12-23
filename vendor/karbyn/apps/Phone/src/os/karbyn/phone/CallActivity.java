package os.karbyn.phone;

import android.app.Activity;
import android.app.KeyguardManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.telecom.Call;
import android.text.format.DateUtils;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageButton;
import android.widget.TextView;

import os.karbyn.people.Avatar;

/** The screen of a normal call. */
public final class CallActivity extends Activity {
    /** Long enough to read that the call is over. */
    private static final long END_MILLIS = 1200;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::show;
    private TextView status;
    private DialPad pad;
    private boolean ending;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(R.layout.call);
        status = findViewById(R.id.status);
        pad = findViewById(R.id.pad);
        pad.setListener(new DialPad.Listener() {
            @Override
            public void onKeyDown(char key) {
                withCall((service, call) -> call.playDtmfTone(key));
                TextView typed = findViewById(R.id.typed);
                typed.append(String.valueOf(key));
            }

            @Override
            public void onKeyUp() {
                withCall((service, call) -> call.stopDtmfTone());
            }
        });
        onClick(R.id.answer, (service, call) -> CallService.answer(call));
        onClick(R.id.decline, (service, call) -> CallService.end(call));
        onClick(R.id.hang_up, (service, call) -> CallService.end(call));
        onClick(R.id.mute, (service, call) -> service.setMuted(!service.isMuted()));
        onClick(R.id.speaker, (service, call) -> service.toggleSpeaker());
        onClick(R.id.hold, (service, call) -> {
            if (service.other() != null || call.getDetails().getState() == Call.STATE_HOLDING) {
                (service.other() != null ? service.other() : call).unhold();
            } else {
                call.hold();
            }
        });
        findViewById(R.id.keypad).setOnClickListener(v -> {
            showPad(findViewById(R.id.pad_area).getVisibility() != View.VISIBLE);
            show();
        });
    }

    @Override
    protected void onStart() {
        super.onStart();
        CallService.setListener(this::show);
        show();
    }

    @Override
    protected void onStop() {
        CallService.setListener(() -> { });
        main.removeCallbacks(tick);
        super.onStop();
    }

    private interface Action {
        void run(CallService service, Call call);
    }

    private void onClick(int id, Action action) {
        findViewById(id).setOnClickListener(v -> withCall(action));
    }

    private void withCall(Action action) {
        CallService service = CallService.current();
        Call call = service == null ? null : service.first();
        if (call != null) {
            action.run(service, call);
        }
    }

    /** The keys need the room of everything that is not a button. */
    private void showPad(boolean shown) {
        findViewById(R.id.pad_area).setVisibility(shown ? View.VISIBLE : View.GONE);
        for (int id : new int[] {R.id.avatar, R.id.gap, R.id.warning}) {
            findViewById(id).setVisibility(shown ? View.GONE : View.VISIBLE);
        }
    }

    private void show() {
        main.removeCallbacks(tick);
        CallService service = CallService.current();
        Call call = service == null ? null : service.first();
        int state = call == null ? Call.STATE_DISCONNECTED : call.getDetails().getState();
        if (state == Call.STATE_DISCONNECTED || state == Call.STATE_DISCONNECTING) {
            status.setText(R.string.ended);
            if (call == null && !ending) {
                ending = true;
                main.postDelayed(this::finishAndRemoveTask, END_MILLIS);
            }
            return;
        }
        if (ending) {
            // The next call came while this one was closing.
            ending = false;
            main.removeCallbacksAndMessages(null);
        }
        String name = Caller.name(this, call);
        String number = Caller.number(call);
        this.<Avatar>findViewById(R.id.avatar).setName(name);
        this.<TextView>findViewById(R.id.name).setText(Caller.title(this, call));
        TextView details = findViewById(R.id.number);
        details.setText(name == null ? null : number);

        boolean ringing = state == Call.STATE_RINGING;
        if (ringing) {
            showPad(false);
        }
        findViewById(R.id.ringing).setVisibility(ringing ? View.VISIBLE : View.GONE);
        findViewById(R.id.talking).setVisibility(ringing ? View.GONE : View.VISIBLE);
        if (state == Call.STATE_ACTIVE) {
            long since = call.getDetails().getConnectTimeMillis();
            status.setText(DateUtils.formatElapsedTime(
                    Math.max(0, System.currentTimeMillis() - since) / 1000));
            main.postDelayed(tick, 1000);
        } else {
            status.setText(ringing ? R.string.incoming_call
                    : state == Call.STATE_HOLDING ? R.string.on_hold : R.string.calling);
        }
        Call other = service.other();
        TextView waiting = findViewById(R.id.waiting);
        waiting.setVisibility(other == null ? View.GONE : View.VISIBLE);
        if (other != null) {
            waiting.setText(getString(R.string.waiting, Caller.title(this, other)));
        }
        mark(R.id.mute, service.isMuted());
        mark(R.id.speaker, service.isOnSpeaker());
        mark(R.id.hold, state == Call.STATE_HOLDING);
        mark(R.id.keypad, findViewById(R.id.pad_area).getVisibility() == View.VISIBLE);
        findViewById(R.id.hold).setEnabled(other != null
                || call.getDetails().can(Call.Details.CAPABILITY_HOLD));
        // A stranger holding the locked phone sees who calls, but no more.
        details.setVisibility(getSystemService(KeyguardManager.class).isDeviceLocked()
                ? View.INVISIBLE : View.VISIBLE);
    }

    private void mark(int id, boolean on) {
        ImageButton button = findViewById(id);
        button.setSelected(on);
        button.setImageTintList(getColorStateList(on ? R.color.on_accent : R.color.text));
    }
}

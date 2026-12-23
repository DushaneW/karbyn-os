package os.karbyn.calls;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.format.DateUtils;
import android.view.View;
import android.view.WindowManager;
import android.widget.PopupMenu;
import android.widget.TextView;

import os.karbyn.calls.core.VoiceChanger;

/** The call screen: ringing, talking and the reason why a call has ended. */
public final class CallActivity extends Activity {
    // Also used by the Messages app.
    static final String INVITE = "invite";
    static final String NAME = "name";
    private static final String INCOMING = "incoming";
    static final String ANSWER = "answer";

    private static final long SHOW_REASON_MILLIS = 2500;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::tick;
    private CallService call;
    private TextView status;

    static Intent incoming(Context context, String name, byte[] invite) {
        return new Intent(context, CallActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(NAME, name).putExtra(INVITE, invite).putExtra(INCOMING, true);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE
                | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setShowWhenLocked(true);
        setTurnScreenOn(true);
        setContentView(R.layout.call);
        status = findViewById(R.id.status);
        findViewById(R.id.answer).setOnClickListener(v -> begin());
        findViewById(R.id.decline).setOnClickListener(v -> decline());
        findViewById(R.id.hang_up).setOnClickListener(v -> call.hangUp());
        findViewById(R.id.mute).setOnClickListener(v -> call.toggleMuted());
        findViewById(R.id.speaker).setOnClickListener(v -> call.toggleSpeaker());
        findViewById(R.id.voice).setOnClickListener(this::chooseVoice);
        open(getIntent(), state != null);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        open(intent, false);
    }

    @Override
    protected void onStart() {
        super.onStart();
        CallService.setListener(this::update);
        update();
    }

    @Override
    protected void onStop() {
        CallService.setListener(null);
        main.removeCallbacks(tick);
        super.onStop();
    }

    private void open(Intent intent, boolean restored) {
        this.<TextView>findViewById(R.id.name).setText(intent.getStringExtra(NAME));
        if (CallService.current() != null || restored || !intent.hasExtra(INVITE)) {
            return;
        }
        if (!isIncoming() || ANSWER.equals(intent.getAction())) {
            begin();
        }
    }

    /** Calls, or answers. */
    private void begin() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.RECORD_AUDIO,
                    Manifest.permission.POST_NOTIFICATIONS}, 0);
            return;
        }
        Notifications.stopRinging(this);
        CallService.start(this, getIntent().getStringExtra(NAME),
                getIntent().getByteArrayExtra(INVITE), !isIncoming());
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            begin();
        } else {
            status.setText(R.string.permission_microphone);
        }
    }

    private void decline() {
        sendBroadcast(new Intent(this, RingingReceiver.class).setAction(RingingReceiver.DECLINE)
                .putExtras(getIntent()));
        finish();
    }

    private boolean isIncoming() {
        return getIntent().getBooleanExtra(INCOMING, false);
    }

    private void update() {
        main.removeCallbacks(tick);
        if (CallService.current() != null) {
            call = CallService.current();
        }
        boolean ringing = call == null && isIncoming();
        boolean talking = call != null && call.state() != CallService.State.ENDED;
        findViewById(R.id.ringing_buttons).setVisibility(ringing ? View.VISIBLE : View.GONE);
        findViewById(R.id.call_buttons).setVisibility(talking ? View.VISIBLE : View.INVISIBLE);
        if (call == null) {
            status.setText(ringing ? R.string.incoming : R.string.connecting);
            main.postDelayed(tick, DateUtils.SECOND_IN_MILLIS);
            return;
        }
        this.<TextView>findViewById(R.id.name).setText(call.name());
        toggle(R.id.mute, call.isMuted());
        toggle(R.id.speaker, call.isSpeaker());
        toggle(R.id.voice, call.voice() != VoiceChanger.Mode.OFF);
        this.<TextView>findViewById(R.id.voice_label).setText(
                call.voice() == VoiceChanger.Mode.OFF ? R.string.voice : label(call.voice()));
        switch (call.state()) {
            case CONNECTING:
                status.setText(R.string.connecting);
                break;
            case RINGING:
                status.setText(R.string.ringing);
                break;
            case ACTIVE:
                if (call.isInterrupted()) {
                    status.setText(R.string.connecting);
                } else {
                    status.setText(DateUtils.formatElapsedTime(
                            (SystemClock.elapsedRealtime() - call.activeSince()) / 1000));
                }
                main.postDelayed(tick, DateUtils.SECOND_IN_MILLIS);
                break;
            default:
                status.setText(call.reason());
                main.postDelayed(this::finish, SHOW_REASON_MILLIS);
                break;
        }
    }

    private void tick() {
        if (call == null && isIncoming() && !Notifications.isRinging(this)
                && CallService.current() == null) {
            // Declined in the notification, or nobody answered.
            finish();
            return;
        }
        update();
    }

    private void toggle(int id, boolean on) {
        findViewById(id).setActivated(on);
        findViewById(id).setStateDescription(getString(on ? R.string.on : R.string.off));
    }

    private void chooseVoice(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        for (VoiceChanger.Mode mode : VoiceChanger.Mode.values()) {
            menu.getMenu().add(0, mode.ordinal(), mode.ordinal(), label(mode));
        }
        menu.setOnMenuItemClickListener(item -> {
            call.setVoice(VoiceChanger.Mode.values()[item.getItemId()]);
            return true;
        });
        menu.show();
    }

    static int label(VoiceChanger.Mode mode) {
        switch (mode) {
            case LOW:
                return R.string.voice_low;
            case HIGH:
                return R.string.voice_high;
            case ROBOT:
                return R.string.voice_robot;
            default:
                return R.string.voice_normal;
        }
    }
}

package os.karbyn.calls;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;

import java.security.GeneralSecurityException;

import os.karbyn.calls.core.CallSession;
import os.karbyn.calls.core.Invite;
import os.karbyn.calls.core.VoiceChanger;

/** Keeps one call running, also when the screen is off. Main thread only. */
public final class CallService extends Service implements CallSession.Listener {
    enum State { CONNECTING, RINGING, ACTIVE, ENDED }

    static final String HANG_UP = "hang-up";
    private static final String OUTGOING = "outgoing";
    private static final long NO_ANSWER_MILLIS = 70000;
    /** The caller's audio arrives at once if the caller is still there. */
    private static final long CALLER_GONE_MILLIS = 8000;

    private static CallService current;
    private static Runnable listener;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final VoiceChanger voice = new VoiceChanger(Audio.SAMPLE_RATE);
    private CallSession session;
    private AudioEngine engine;
    private Invite invite;
    private ToneGenerator ringback;
    private PowerManager.WakeLock awake;
    private PowerManager.WakeLock nearEar;
    private String name;
    private boolean outgoing;
    private boolean speaker;
    private State state = State.CONNECTING;
    private int reason;
    private long activeSince;

    static void start(Context context, String name, byte[] invite, boolean outgoing) {
        context.startForegroundService(new Intent(context, CallService.class)
                .putExtra(CallActivity.NAME, name)
                .putExtra(CallActivity.INVITE, invite)
                .putExtra(OUTGOING, outgoing));
    }

    /** The call in progress, or null. */
    static CallService current() {
        return current;
    }

    /** Runs after every change; after the last one state() is ENDED. */
    static void setListener(Runnable changed) {
        listener = changed;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int id) {
        if (HANG_UP.equals(intent.getAction())) {
            hangUp();
            return START_NOT_STICKY;
        }
        if (session != null) {
            return START_NOT_STICKY;
        }
        name = intent.getStringExtra(CallActivity.NAME);
        outgoing = intent.getBooleanExtra(OUTGOING, false);
        invite = Invite.decode(intent.getByteArrayExtra(CallActivity.INVITE));
        startForeground(Notifications.ONGOING, Notifications.ongoing(this, name),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
        current = this;
        if (invite == null) {
            end(R.string.failed);
            return START_NOT_STICKY;
        }
        voice.setMode(new Settings(this).voice());
        try {
            session = new CallSession(invite, this);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
        AudioManager audio = getSystemService(AudioManager.class);
        audio.setMode(AudioManager.MODE_IN_COMMUNICATION);
        PowerManager power = getSystemService(PowerManager.class);
        awake = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "karbyn:call");
        awake.acquire();
        nearEar = power.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "karbyn:ear");
        nearEar.acquire();
        engine = new AudioEngine(session, voice, () -> main.post(() -> end(R.string.no_microphone)));
        session.start();
        engine.start();
        changed();
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        if (state != State.ENDED && session != null) {
            end(R.string.ended);
        }
        super.onDestroy();
    }

    String name() {
        return name;
    }

    State state() {
        return state;
    }

    /** Text resource that says why the call has ended. */
    int reason() {
        return reason;
    }

    /** In SystemClock.elapsedRealtime(). */
    long activeSince() {
        return activeSince;
    }

    boolean isInterrupted() {
        return session.isInterrupted();
    }

    boolean isMuted() {
        return engine != null && engine.isMuted();
    }

    void toggleMuted() {
        engine.setMuted(!engine.isMuted());
        changed();
    }

    boolean isSpeaker() {
        return speaker;
    }

    void toggleSpeaker() {
        AudioManager audio = getSystemService(AudioManager.class);
        if (speaker) {
            audio.clearCommunicationDevice();
            speaker = false;
        } else {
            for (AudioDeviceInfo device : audio.getAvailableCommunicationDevices()) {
                if (device.getType() == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) {
                    speaker = audio.setCommunicationDevice(device);
                }
            }
        }
        if (speaker && nearEar.isHeld()) {
            nearEar.release();
        } else if (!speaker && !nearEar.isHeld()) {
            nearEar.acquire();
        }
        changed();
    }

    VoiceChanger.Mode voice() {
        return voice.mode();
    }

    void setVoice(VoiceChanger.Mode mode) {
        voice.setMode(mode);
        changed();
    }

    void hangUp() {
        end(R.string.ended);
    }

    @Override
    public void onConnected() {
        main.post(() -> {
            if (state != State.CONNECTING) {
                return;
            }
            if (outgoing) {
                state = State.RINGING;
                ringback = new ToneGenerator(AudioManager.STREAM_VOICE_CALL, 60);
                ringback.startTone(ToneGenerator.TONE_SUP_RINGTONE);
                main.postDelayed(() -> endIfWaiting(R.string.no_answer), NO_ANSWER_MILLIS);
            } else {
                main.postDelayed(() -> endIfWaiting(R.string.over), CALLER_GONE_MILLIS);
            }
            changed();
        });
    }

    @Override
    public void onPeerJoined() {
        main.post(() -> {
            if (state == State.CONNECTING || state == State.RINGING) {
                stopRingback();
                state = State.ACTIVE;
                activeSince = SystemClock.elapsedRealtime();
                changed();
            }
        });
    }

    @Override
    public void onPeerLeft() {
        main.post(() -> {
            if (state == State.ACTIVE && session.streams().isEmpty()) {
                end(R.string.ended);
            } else if (state == State.RINGING) {
                end(R.string.declined);
            }
        });
    }

    @Override
    public void onFailed() {
        main.post(() -> end(R.string.failed));
    }

    private void endIfWaiting(int why) {
        if (state == State.CONNECTING || state == State.RINGING) {
            end(why);
        }
    }

    private void end(int why) {
        if (state == State.ENDED) {
            return;
        }
        state = State.ENDED;
        reason = why;
        main.removeCallbacksAndMessages(null);
        stopRingback();
        if (session != null) {
            engine.stop();
            session.close();
            invite.destroy();
            AudioManager audio = getSystemService(AudioManager.class);
            audio.clearCommunicationDevice();
            audio.setMode(AudioManager.MODE_NORMAL);
            awake.release();
            if (nearEar.isHeld()) {
                nearEar.release();
            }
        }
        changed();
        current = null;
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    private void stopRingback() {
        if (ringback != null) {
            ringback.release();
            ringback = null;
        }
    }

    private static void changed() {
        if (listener != null) {
            listener.run();
        }
    }
}

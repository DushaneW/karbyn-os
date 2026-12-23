package os.karbyn.calls;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import os.karbyn.calls.core.VoiceChanger;
import os.karbyn.people.Avatar;

/** Everybody who can be called encrypted, and the voice that calls start with. */
public final class PeopleActivity extends Activity {
    private static final int REQUEST_TEST = 1;

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private Settings settings;
    private LinearLayout voices;
    private Button test;
    private TextView voiceText;
    private VoiceTest running;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        setContentView(R.layout.people);
        settings = new Settings(this);
        voices = findViewById(R.id.voices);
        test = findViewById(R.id.test);
        voiceText = findViewById(R.id.voice_text);
        for (VoiceChanger.Mode mode : VoiceChanger.Mode.values()) {
            Button button = (Button) getLayoutInflater().inflate(R.layout.voice, voices, false);
            button.setText(CallActivity.label(mode));
            button.setOnClickListener(v -> {
                settings.setVoice(mode);
                showVoice();
            });
            voices.addView(button);
        }
        test.setOnClickListener(v -> testVoice());
        findViewById(R.id.settings).setOnClickListener(v -> openSettings());
        findViewById(R.id.no_relay).setOnClickListener(v -> openSettings());
        findViewById(R.id.add).setOnClickListener(v -> {
            Intent messages = MessagesApp.open(this);
            if (messages != null) {
                startActivity(messages);
            }
        });
    }

    @Override
    protected void onStart() {
        super.onStart();
        showVoice();
        findViewById(R.id.no_relay).setVisibility(
                settings.chooseRelay() == null ? View.VISIBLE : View.GONE);
        Context context = getApplicationContext();
        worker.execute(() -> {
            List<MessagesApp.Person> people = MessagesApp.people(context);
            main.post(() -> showPeople(people));
        });
    }

    @Override
    protected void onStop() {
        stopTest();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        worker.shutdown();
        super.onDestroy();
    }

    private void openSettings() {
        startActivity(new Intent(this, SettingsActivity.class));
    }

    private void showPeople(List<MessagesApp.Person> people) {
        LinearLayout list = findViewById(R.id.people);
        list.removeAllViews();
        boolean empty = people == null || people.isEmpty();
        findViewById(R.id.nobody).setVisibility(empty ? View.VISIBLE : View.GONE);
        if (empty) {
            this.<TextView>findViewById(R.id.nobody_text)
                    .setText(people == null ? R.string.people_locked : R.string.nobody);
            return;
        }
        for (MessagesApp.Person person : people) {
            View row = getLayoutInflater().inflate(R.layout.callee, list, false);
            row.<Avatar>findViewById(R.id.avatar).setName(person.name);
            row.<TextView>findViewById(R.id.name).setText(person.name);
            row.setOnClickListener(v -> call(person));
            list.addView(row);
        }
    }

    private void call(MessagesApp.Person person) {
        if (settings.chooseRelay() == null) {
            openSettings();
            return;
        }
        LinearLayout list = findViewById(R.id.people);
        setEnabled(list, false);
        Context context = getApplicationContext();
        worker.execute(() -> {
            Intent call = MessagesApp.call(context, person);
            main.post(() -> {
                setEnabled(list, true);
                if (call != null) {
                    startActivity(call);
                } else {
                    Toast.makeText(this, R.string.no_invite, Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    /** A second tap would send a second invite. */
    private static void setEnabled(LinearLayout list, boolean enabled) {
        for (int i = 0; i < list.getChildCount(); i++) {
            list.getChildAt(i).setEnabled(enabled);
        }
    }

    private void showVoice() {
        int chosen = settings.voice().ordinal();
        for (int i = 0; i < voices.getChildCount(); i++) {
            Button button = (Button) voices.getChildAt(i);
            button.setActivated(i == chosen);
            button.setTextColor(getColor(i == chosen ? R.color.on_accent : R.color.text));
        }
    }

    private void testVoice() {
        if (running != null) {
            stopTest();
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.RECORD_AUDIO}, REQUEST_TEST);
            return;
        }
        test.setText(R.string.stop);
        running = VoiceTest.start(settings.voice(), step -> {
            switch (step) {
                case RECORDING:
                    voiceText.setText(R.string.speak_now);
                    break;
                case PLAYING:
                    voiceText.setText(R.string.how_you_sound);
                    break;
                default:
                    stopTest();
                    if (step == VoiceTest.Step.FAILED) {
                        voiceText.setText(R.string.no_microphone);
                    }
                    break;
            }
        });
    }

    private void stopTest() {
        if (running != null) {
            running.cancel();
            running = null;
        }
        test.setText(R.string.try_voice);
        voiceText.setText(R.string.voice_text);
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        if (request == REQUEST_TEST && results.length > 0) {
            if (results[0] == PackageManager.PERMISSION_GRANTED) {
                testVoice();
            } else {
                voiceText.setText(R.string.permission_microphone);
            }
        }
    }
}

package os.karbyn.lock;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.format.DateUtils;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.window.OnBackInvokedDispatcher;

import os.karbyn.common.Attempts;

/** Asks for the app password, or for a new one if the app needs one and has none yet. */
public final class LockActivity extends Activity {
    private final Handler main = new Handler(Looper.getMainLooper());
    private Lock lock;
    private EditText field;
    private EditText repeat;
    private Button open;
    private TextView message;
    private boolean creating;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        // Nobody may lay a window over this one to steal taps.
        getWindow().setHideOverlayWindows(true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        setContentView(R.layout.lock);
        lock = LockedApp.of(this).lock();
        this.<TextView>findViewById(R.id.title).setText(getApplicationInfo().loadLabel(getPackageManager()));
        field = findViewById(R.id.password);
        repeat = findViewById(R.id.repeat);
        open = findViewById(R.id.open);
        message = findViewById(R.id.message);
        PasswordDialog.protect(field);
        PasswordDialog.protect(repeat);
        open.setOnClickListener(v -> tryPassword());
        TextView.OnEditorActionListener done = (view, action, event) -> {
            if (action == EditorInfo.IME_ACTION_DONE) {
                tryPassword();
            }
            return action == EditorInfo.IME_ACTION_DONE;
        };
        field.setOnEditorActionListener(done);
        repeat.setOnEditorActionListener(done);
        findViewById(R.id.forgotten).setOnClickListener(v -> askDelete());
        // Back leaves the app instead of returning to the empty screen behind.
        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT, () -> moveTaskToBack(true));
    }

    @Override
    protected void onStart() {
        super.onStart();
        lock.state(state -> {
            if (!state.locked) {
                finish();
            } else {
                showForm(!state.hasPassword);
            }
        });
    }

    @Override
    protected void onDestroy() {
        main.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private void showForm(boolean create) {
        creating = create;
        repeat.setVisibility(create ? View.VISIBLE : View.GONE);
        field.setImeOptions(create ? EditorInfo.IME_ACTION_NEXT : EditorInfo.IME_ACTION_DONE);
        PasswordDialog.protect(field);
        findViewById(R.id.forgotten).setVisibility(create ? View.GONE : View.VISIBLE);
        open.setText(create ? R.string.set_password : R.string.open);
        if (create) {
            message.setText(lock.passwordHint());
        }
    }

    private void tryPassword() {
        if (field.length() == 0 || !open.isEnabled()) {
            return;
        }
        if (creating) {
            char[] password = PasswordDialog.takeNew(field, repeat);
            if (password != null) {
                open.setEnabled(false);
                lock.setPassword(password, this::finish);
            }
            return;
        }
        open.setEnabled(false);
        message.setText(R.string.checking);
        lock.unlock(PasswordDialog.take(field), result -> {
            if (result == Attempts.RIGHT) {
                finish();
            } else if (result == Attempts.WRONG) {
                message.setText(R.string.wrong_password);
                open.setEnabled(true);
            } else {
                countDown(SystemClock.elapsedRealtime() + result);
            }
        });
    }

    private void countDown(long end) {
        long seconds = (end - SystemClock.elapsedRealtime() + 999) / 1000;
        if (seconds <= 0) {
            message.setText(null);
            open.setEnabled(true);
            return;
        }
        message.setText(getString(R.string.wait, DateUtils.formatElapsedTime(seconds)));
        main.postDelayed(() -> countDown(end), 1000);
    }

    private void askDelete() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.forgotten)
                .setMessage(lock.eraseQuestion())
                .setPositiveButton(R.string.delete, (dialog, which) ->
                        lock.erase(this::finish))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }
}

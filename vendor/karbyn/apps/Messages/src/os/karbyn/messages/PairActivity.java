package os.karbyn.messages;

import android.Manifest;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.util.function.Consumer;

import os.karbyn.lock.ProtectedActivity;
import os.karbyn.messages.protocol.QrFrames;

/**
 * Pairs two phones in one room. The inviting side shows its code and then scans; the other side
 * scans and then shows its code.
 */
public final class PairActivity extends ProtectedActivity {
    static final String[] SMS_PERMISSIONS = {Manifest.permission.SEND_SMS,
            Manifest.permission.RECEIVE_SMS, Manifest.permission.POST_NOTIFICATIONS};
    private static final int REQUEST_SMS = 1;
    private static final int REQUEST_CAMERA = 2;

    private Repository repository;
    private QrView code;
    private ScannerView scanner;
    private TextView text;
    private TextView progress;
    private Button primary;
    private Button secondary;

    private QrFrames.Collector collector;
    private Consumer<byte[]> onScanned;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE
                | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(R.layout.pair);
        repository = Repository.get(this);
        code = findViewById(R.id.code);
        scanner = findViewById(R.id.scanner);
        text = findViewById(R.id.text);
        progress = findViewById(R.id.progress);
        primary = findViewById(R.id.primary);
        secondary = findViewById(R.id.secondary);
        scanner.setCallbacks(this::onText, () -> showStart(R.string.camera_error));
        showStart(R.string.pair_intro);
        repository.ownNumber(number -> {
            if (number == null) {
                askNumber();
            }
        });
    }

    private void showStart(int message) {
        show(null, message);
        button(primary, R.string.show_code, v -> showInvite());
        button(secondary, R.string.scan_code, v -> scan(R.string.scan_other, this::acceptInvite));
        setBright(false);
    }

    private void showInvite() {
        if (!hasSmsPermissions()) {
            return;
        }
        repository.createInvite(invite -> {
            code.show(invite);
            show(code, R.string.show_invite);
            setBright(true);
            button(primary, R.string.scan_their_code,
                    v -> scan(R.string.scan_other, this::finishPairing));
            button(secondary, 0, null);
        });
    }

    private void finishPairing(byte[] answer) {
        askName(name -> repository.finishPairing(answer, name, this::openChat, this::showInvalid));
    }

    private void acceptInvite(byte[] invite) {
        askName(name -> repository.acceptInvite(invite, name, accepted -> {
            code.show(accepted.answer);
            show(code, R.string.show_answer);
            setBright(true);
            button(primary, R.string.done, v -> openChat(accepted.contact));
            button(secondary, 0, null);
        }, this::showInvalid));
    }

    private void scan(int message, Consumer<byte[]> result) {
        if (!hasSmsPermissions()) {
            return;
        }
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.CAMERA}, REQUEST_CAMERA);
            return;
        }
        collector = new QrFrames.Collector();
        onScanned = result;
        show(scanner, message);
        setBright(false);
        button(primary, 0, null);
        button(secondary, android.R.string.cancel, v -> showStart(R.string.pair_intro));
    }

    private void onText(String frame) {
        if (onScanned == null) {
            return;
        }
        byte[] payload = collector.add(frame);
        if (payload != null) {
            Consumer<byte[]> result = onScanned;
            onScanned = null;
            show(null, 0);
            result.accept(payload);
        } else if (collector.total() > 0) {
            progress.setText(String.format("%d / %d", collector.received(), collector.total()));
        }
    }

    private void showInvalid() {
        showStart(R.string.invalid_code);
    }

    private void openChat(long contact) {
        startActivity(ChatActivity.intent(this, contact));
        finish();
    }

    private void show(View content, int message) {
        code.setVisibility(content == code ? View.VISIBLE : View.GONE);
        scanner.setVisibility(content == scanner ? View.VISIBLE : View.GONE);
        progress.setText(null);
        text.setText(message == 0 ? null : getString(message));
        if (content == code) {
            progress.setText(getString(R.string.code_parts, code.parts()));
        }
    }

    private static void button(Button button, int label, View.OnClickListener action) {
        button.setVisibility(label == 0 ? View.GONE : View.VISIBLE);
        if (label != 0) {
            button.setText(label);
            button.setOnClickListener(action);
        }
    }

    /** Codes are easier to scan from a bright screen. */
    private void setBright(boolean bright) {
        WindowManager.LayoutParams attributes = getWindow().getAttributes();
        attributes.screenBrightness = bright ? WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL
                : WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
        getWindow().setAttributes(attributes);
    }

    private boolean hasSmsPermissions() {
        if (checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(Manifest.permission.RECEIVE_SMS)
                == PackageManager.PERMISSION_GRANTED) {
            return true;
        }
        requestPermissions(SMS_PERMISSIONS, REQUEST_SMS);
        return false;
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        for (int i = 0; i < results.length; i++) {
            if (results[i] != PackageManager.PERMISSION_GRANTED
                    && !permissions[i].equals(Manifest.permission.POST_NOTIFICATIONS)) {
                text.setText(request == REQUEST_CAMERA
                        ? R.string.permission_camera : R.string.permission_sms);
                return;
            }
        }
    }

    private void askNumber() {
        EditText field = field(R.string.own_number, InputType.TYPE_CLASS_PHONE);
        ask(R.string.own_number, R.string.own_number_hint, field, () -> {
            String number = repository.normalizeNumber(field.getText().toString());
            if (number == null) {
                field.setError(getString(R.string.invalid_number));
                return false;
            }
            repository.setOwnNumber(number, () -> { });
            return true;
        }, this::finish);
    }

    private void askName(Consumer<String> result) {
        EditText field = field(R.string.person_name,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        ask(R.string.who_is_this, 0, field, () -> {
            String name = field.getText().toString().trim();
            if (name.isEmpty()) {
                field.setError(getString(R.string.person_name));
                return false;
            }
            result.accept(name);
            return true;
        }, () -> showStart(R.string.pair_intro));
    }

    private EditText field(int label, int type) {
        EditText field = new EditText(this);
        field.setHint(label);
        field.setInputType(type);
        field.setMinHeight(getResources().getDimensionPixelSize(R.dimen.touch_target));
        return field;
    }

    private interface Submit {
        /** Returns whether the dialog can close. */
        boolean run();
    }

    private void ask(int title, int message, EditText field, Submit submit, Runnable cancel) {
        FrameLayout frame = new FrameLayout(this);
        int padding = getResources().getDimensionPixelSize(R.dimen.dialog_padding);
        frame.setPadding(padding, 0, padding, 0);
        frame.addView(field);
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(frame)
                .setPositiveButton(R.string.next, null)
                .setNegativeButton(android.R.string.cancel, (d, which) -> d.cancel())
                .setOnCancelListener(d -> cancel.run());
        if (message != 0) {
            builder.setMessage(message);
        }
        AlertDialog dialog = builder.create();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.setCanceledOnTouchOutside(false);
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (submit.run()) {
                dialog.dismiss();
            }
        });
        field.requestFocus();
    }
}

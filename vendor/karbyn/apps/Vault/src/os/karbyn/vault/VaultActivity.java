package os.karbyn.vault;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.webkit.MimeTypeMap;
import android.widget.EditText;
import android.widget.TextView;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.GeneralSecurityException;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import os.karbyn.vault.crypto.VaultException;
import os.karbyn.vault.crypto.VaultFile;

public final class VaultActivity extends Activity {
    private static final String TAG = "KarbynVault";
    private static final int PICK_PLAIN = 1;
    private static final int PICK_VAULT = 2;
    private static final int SAVE_VAULT = 3;
    private static final int SAVE_PLAIN = 4;

    private static final String UNKNOWN_TYPE = "application/octet-stream";
    private static final int MIN_PASSWORD_LENGTH = 12;

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    private View encryptButton;
    private View decryptButton;
    private View progress;
    private TextView status;
    private AlertDialog dialog;

    private Uri source;
    private char[] password;
    private VaultFile.Reader reader;

    private interface Task {
        /** Runs on the worker thread and returns what to do next on the main thread. */
        Runnable run() throws IOException, GeneralSecurityException;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Nobody may lay a window over this one to steal taps.
            getWindow().setHideOverlayWindows(true);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        setContentView(R.layout.vault);
        encryptButton = findViewById(R.id.encrypt);
        decryptButton = findViewById(R.id.decrypt);
        progress = findViewById(R.id.progress);
        status = (TextView) findViewById(R.id.status);
        encryptButton.setOnClickListener(v -> pick(PICK_PLAIN));
        decryptButton.setOnClickListener(v -> pick(PICK_VAULT));
        if (state == null) {
            handleShare(getIntent());
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (encryptButton.isEnabled()) {
            handleShare(intent);
        }
    }

    @Override
    protected void onDestroy() {
        if (dialog != null) {
            dialog.dismiss();
        }
        // Queued behind any running task, which may still be using the reader and the password.
        worker.execute(this::reset);
        worker.shutdown();
        super.onDestroy();
    }

    private void handleShare(Intent intent) {
        if (!Intent.ACTION_SEND.equals(intent.getAction())) {
            return;
        }
        Uri shared = intent.getParcelableExtra(Intent.EXTRA_STREAM);
        if (shared != null && "content".equals(shared.getScheme())) {
            source = shared;
            askNewPassword();
        }
    }

    private void pick(int request) {
        reset();
        show(R.color.text, null);
        start(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*"), request);
    }

    private void save(String name, String type, int request) {
        start(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .setType(type)
                .putExtra(Intent.EXTRA_TITLE, name), request);
    }

    /** With the right type the picker numbers copies as "a (1).pdf" and not "a.pdf (1)". */
    private static String typeOf(String name) {
        String extension = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        String type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension);
        return type == null ? UNKNOWN_TYPE : type;
    }

    private void start(Intent intent, int request) {
        try {
            startActivityForResult(intent.addCategory(Intent.CATEGORY_OPENABLE), request);
        } catch (ActivityNotFoundException e) {
            Log.e(TAG, "no document picker", e);
            reset();
            fail(R.string.error_io);
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        Uri uri = result == RESULT_OK && data != null ? data.getData() : null;
        if (uri == null) {
            reset();
            return;
        }
        switch (request) {
            case PICK_PLAIN:
                source = uri;
                askNewPassword();
                break;
            case PICK_VAULT:
                source = uri;
                askPassword();
                break;
            case SAVE_VAULT:
                encryptTo(uri);
                break;
            case SAVE_PLAIN:
                decryptTo(uri);
                break;
            default:
                break;
        }
    }

    private void askNewPassword() {
        View form = getLayoutInflater().inflate(R.layout.password, null);
        EditText first = passwordField(form, R.id.password);
        EditText second = passwordField(form, R.id.repeat);
        showForm(form, R.string.new_password, first, second, () -> {
            if (first.length() < MIN_PASSWORD_LENGTH) {
                return reject(first, getString(R.string.password_too_short, MIN_PASSWORD_LENGTH));
            }
            char[] repeated = take(second);
            password = take(first);
            boolean same = Arrays.equals(password, repeated);
            Arrays.fill(repeated, '\0');
            if (!same) {
                reset(source);
                return reject(first, getString(R.string.passwords_differ));
            }
            // The suggested name says nothing about the content; the real one is stored encrypted.
            save(new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date()) + ".karbyn",
                    UNKNOWN_TYPE, SAVE_VAULT);
            return true;
        });
    }

    private void askPassword() {
        View form = getLayoutInflater().inflate(R.layout.password, null);
        form.findViewById(R.id.hint).setVisibility(View.GONE);
        form.findViewById(R.id.repeat).setVisibility(View.GONE);
        EditText field = passwordField(form, R.id.password);
        showForm(form, R.string.enter_password, field, field, () -> {
            if (field.length() == 0) {
                return reject(field, getString(R.string.enter_password));
            }
            password = take(field);
            openVault();
            return true;
        });
    }

    /** Android only shows the message of the focused field. */
    private static boolean reject(EditText field, String message) {
        field.requestFocus();
        field.setError(message);
        return false;
    }

    private interface Submit {
        /** Returns whether the dialog can close. */
        boolean run();
    }

    private void showForm(View form, int title, EditText first, EditText last, Submit submit) {
        dialog = new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(form)
                .setPositiveButton(R.string.next, null)
                .setNegativeButton(android.R.string.cancel, (d, which) -> d.cancel())
                .setOnCancelListener(d -> reset())
                .create();
        // Dialog windows do not inherit the flag from the activity.
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.getWindow().setSoftInputMode(
                WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        dialog.setCanceledOnTouchOutside(false);
        dialog.show();
        Runnable accept = () -> {
            if (submit.run()) {
                dialog.dismiss();
            }
        };
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> accept.run());
        last.setOnEditorActionListener((v, action, event) -> {
            if (action == EditorInfo.IME_ACTION_DONE) {
                accept.run();
            }
            return action == EditorInfo.IME_ACTION_DONE;
        });
        first.requestFocus();
    }

    private static EditText passwordField(View form, int id) {
        EditText field = (EditText) form.findViewById(id);
        field.setImeOptions(field.getImeOptions() | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        field.setSaveEnabled(false);
        // Password fields are monospaced by default, their hint included.
        field.setTypeface(Typeface.DEFAULT);
        return field;
    }

    private static char[] take(EditText field) {
        Editable text = field.getText();
        char[] chars = new char[text.length()];
        text.getChars(0, chars.length, chars, 0);
        text.clear();
        return chars;
    }

    private void encryptTo(Uri target) {
        if (password == null) {
            abandon(target);
            return;
        }
        if (target.equals(source)) {
            reset();
            fail(R.string.error_same_file);
            return;
        }
        work(R.string.encrypting, target, () -> {
            try (InputStream in = openInput(source); OutputStream out = openOutput(target)) {
                VaultFile.encrypt(in, out, displayName(source), password);
            }
            return () -> show(R.color.text, getString(R.string.encrypted));
        });
    }

    private void openVault() {
        work(R.string.checking_password, null, () -> {
            InputStream in = openInput(source);
            try {
                reader = new VaultFile.Reader(in, password);
            } finally {
                if (reader == null) {
                    in.close();
                }
            }
            String name = safeName(reader.name());
            return () -> {
                show(R.color.text, null);
                save(name, typeOf(name), SAVE_PLAIN);
            };
        });
    }

    private void decryptTo(Uri target) {
        if (reader == null) {
            abandon(target);
            return;
        }
        if (target.equals(source)) {
            reset();
            fail(R.string.error_same_file);
            return;
        }
        work(R.string.decrypting, target, () -> {
            try (OutputStream out = openOutput(target)) {
                reader.copyTo(out);
            }
            String name = displayName(target);
            return () -> show(R.color.text, getString(R.string.decrypted, name));
        });
    }

    /** The process was killed behind the file picker, and the password is gone with it. */
    private void abandon(Uri target) {
        reset();
        discard(target);
        fail(R.string.error_interrupted);
    }

    /** Runs a task with the buttons blocked; on failure deletes the incomplete output. */
    private void work(int message, Uri output, Task task) {
        setBusy(true);
        show(R.color.text, getString(message));
        worker.execute(() -> {
            Runnable next;
            try {
                next = task.run();
                if (output != null) {
                    reset();
                }
            } catch (IOException | GeneralSecurityException | SecurityException
                    | OutOfMemoryError e) {
                // Messages can contain file names, which do not belong in the system log.
                Log.e(TAG, "operation failed: " + e.getClass().getSimpleName());
                reset();
                discard(output);
                next = () -> fail(describe(e));
            }
            Runnable finish = next;
            main.post(() -> {
                if (!isDestroyed()) {
                    setBusy(false);
                    finish.run();
                }
            });
        });
    }

    private void setBusy(boolean busy) {
        encryptButton.setEnabled(!busy);
        decryptButton.setEnabled(!busy);
        progress.setVisibility(busy ? View.VISIBLE : View.GONE);
        if (busy) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    private void fail(int message) {
        show(R.color.error, getString(message));
    }

    private void show(int color, String message) {
        status.setTextColor(getColor(color));
        status.setText(message);
        status.post(() -> status.requestRectangleOnScreen(
                new Rect(0, 0, status.getWidth(), status.getHeight())));
    }

    private static int describe(Throwable error) {
        if (error instanceof OutOfMemoryError) {
            return R.string.error_memory;
        }
        if (error instanceof VaultException) {
            switch (((VaultException) error).reason) {
                case NOT_A_VAULT:
                    return R.string.error_not_a_vault;
                case UNSUPPORTED:
                    return R.string.error_unsupported;
                case WRONG_PASSWORD:
                    return R.string.error_wrong_password;
                default:
                    return R.string.error_damaged;
            }
        }
        return R.string.error_io;
    }

    private void reset() {
        reset(null);
    }

    private void reset(Uri keptSource) {
        source = keptSource;
        if (password != null) {
            Arrays.fill(password, '\0');
            password = null;
        }
        if (reader != null) {
            try {
                reader.close();
            } catch (IOException e) {
                Log.w(TAG, "closing the vault failed: " + e.getClass().getSimpleName());
            }
            reader = null;
        }
    }

    private InputStream openInput(Uri uri) throws IOException {
        InputStream in = getContentResolver().openInputStream(uri);
        if (in == null) {
            throw new FileNotFoundException(uri.toString());
        }
        return in;
    }

    private OutputStream openOutput(Uri uri) throws IOException {
        OutputStream out = getContentResolver().openOutputStream(uri, "wt");
        if (out == null) {
            throw new FileNotFoundException(uri.toString());
        }
        return out;
    }

    private void discard(Uri output) {
        if (output == null) {
            return;
        }
        try {
            DocumentsContract.deleteDocument(getContentResolver(), output);
        } catch (FileNotFoundException | RuntimeException e) {
            Log.w(TAG, "incomplete output was not deleted: " + e.getClass().getSimpleName());
        }
    }

    private String displayName(Uri uri) {
        String[] columns = {OpenableColumns.DISPLAY_NAME};
        try (Cursor cursor = getContentResolver().query(uri, columns, null, null, null)) {
            if (cursor != null && cursor.moveToFirst() && cursor.getString(0) != null) {
                return safeName(cursor.getString(0));
            }
        }
        return safeName(uri.getLastPathSegment());
    }

    /** Names come from other apps and from vault files, so they must not carry a path. */
    private static String safeName(String name) {
        if (name == null) {
            return "file";
        }
        String last = name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1);
        last = last.length() > 200 ? last.substring(0, 200) : last;
        return last.isEmpty() || last.equals(".") || last.equals("..") ? "file" : last;
    }
}

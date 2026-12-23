package os.karbyn.lock;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.format.DateUtils;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Arrays;
import java.util.function.BooleanSupplier;

import os.karbyn.common.Attempts;
import os.karbyn.common.SecretBox;

/** Sets, changes and removes the app password. */
public final class PasswordDialog {
    private PasswordDialog() {}

    public static void set(Activity activity) {
        View form = activity.getLayoutInflater().inflate(R.layout.password, null);
        EditText first = form.findViewById(R.id.password);
        EditText second = form.findViewById(R.id.repeat);
        protect(first);
        protect(second);
        form.<TextView>findViewById(R.id.hint).setText(LockedApp.of(activity).lock().passwordHint());
        show(activity, R.string.set_password, form, first, () -> {
            char[] password = takeNew(first, second);
            if (password == null) {
                return false;
            }
            LockedApp.of(activity).lock().setPassword(password, () -> Toast.makeText(
                    activity, R.string.password_set, Toast.LENGTH_SHORT).show());
            return true;
        });
    }

    public static void change(Activity activity) {
        askCurrent(activity, R.string.change_password, () -> set(activity));
    }

    public static void remove(Activity activity, Runnable remove) {
        askCurrent(activity, R.string.remove_password, remove);
    }

    /** An unlocked phone in the wrong hands must not be enough to change the password. */
    private static void askCurrent(Activity activity, int title, Runnable right) {
        View form = activity.getLayoutInflater().inflate(R.layout.password, null);
        form.findViewById(R.id.repeat).setVisibility(View.GONE);
        TextView hint = form.findViewById(R.id.hint);
        hint.setText(R.string.enter_password);
        EditText field = form.findViewById(R.id.password);
        protect(field);
        show(activity, title, form, field, () -> {
            if (field.length() == 0) {
                return false;
            }
            LockedApp.of(activity).lock().unlock(take(field), result -> {
                if (result == Attempts.RIGHT) {
                    right.run();
                } else {
                    Toast.makeText(activity, result == Attempts.WRONG
                            ? activity.getString(R.string.wrong_password)
                            : activity.getString(R.string.wait,
                                    DateUtils.formatElapsedTime((result + 999) / 1000)),
                            Toast.LENGTH_LONG).show();
                }
            });
            return true;
        });
    }

    /** Returns null after telling what is wrong with the new password. */
    static char[] takeNew(EditText first, EditText second) {
        if (first.length() < SecretBox.MIN_PASSWORD_LENGTH) {
            return reject(first, first.getContext().getString(
                    R.string.password_too_short, SecretBox.MIN_PASSWORD_LENGTH));
        }
        char[] repeated = take(second);
        char[] password = take(first);
        boolean same = Arrays.equals(password, repeated);
        Arrays.fill(repeated, '\0');
        if (!same) {
            Arrays.fill(password, '\0');
            return reject(first, first.getContext().getString(R.string.passwords_differ));
        }
        return password;
    }

    static void protect(EditText field) {
        field.setImeOptions(field.getImeOptions() | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        field.setSaveEnabled(false);
        // Password fields are monospaced by default, their hint included.
        field.setTypeface(Typeface.DEFAULT);
    }

    /** Empties the field. The caller has to overwrite the result. */
    static char[] take(EditText field) {
        Editable text = field.getText();
        char[] chars = new char[text.length()];
        text.getChars(0, chars.length, chars, 0);
        text.clear();
        return chars;
    }

    /** The dialog closes when submit returns true. */
    private static void show(Activity activity, int title, View form, EditText first,
            BooleanSupplier submit) {
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(title)
                .setView(form)
                .setPositiveButton(R.string.next, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.getWindow().setSoftInputMode(
                WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        dialog.setCanceledOnTouchOutside(false);
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (submit.getAsBoolean()) {
                dialog.dismiss();
            }
        });
        first.requestFocus();
    }

    private static char[] reject(EditText field, String message) {
        field.requestFocus();
        field.setError(message);
        return null;
    }
}

package os.karbyn.shield;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.KeyguardManager;
import android.app.admin.DevicePolicyManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import java.time.LocalDate;

/** The emergency restart, the tripwires, and what is not as safe as it could be. */
public final class ShieldActivity extends Activity {
    /** The system's own switch for five presses of the power button. */
    private static final String GESTURE_ENABLED = "emergency_gesture_enabled";

    private Preferences preferences;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        // Nobody may lay a window over this one to steal taps.
        getWindow().setHideOverlayWindows(true);
        setContentView(R.layout.shield);
        preferences = new Preferences(this);
        boolean available = Panic.isAvailable(this);
        HoldButton panic = findViewById(R.id.panic);
        panic.setEnabled(available);
        panic.setAction(() -> Panic.trigger(this, preferences.get(Preferences.POWER_OFF)));
        this.<TextView>findViewById(R.id.hold).setText(
                available ? R.string.hold : R.string.unavailable);
        bind(R.id.power_off, Preferences.POWER_OFF, available);
        bindPowerButton(available);
        bind(R.id.cable, Preferences.CABLE, available);
        bind(R.id.sim, Preferences.SIM, available);
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, 0);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        bindWrongPassword();
        showChecks();
    }

    private void showChecks() {
        LinearLayout checks = findViewById(R.id.checks);
        checks.removeAllViews();
        DevicePolicyManager policy = getSystemService(DevicePolicyManager.class);
        boolean secure = getSystemService(KeyguardManager.class).isDeviceSecure();
        boolean emulator = SystemState.isEmulator();
        findViewById(R.id.emulator).setVisibility(emulator ? View.VISIBLE : View.GONE);
        if (!emulator) {
            addSystemChecks(checks);
        }
        addCheck(checks, R.string.strong_lock, secure && policy.getPasswordComplexity()
                == DevicePolicyManager.PASSWORD_COMPLEXITY_HIGH,
                new Intent(DevicePolicyManager.ACTION_SET_NEW_PASSWORD));
        addCheck(checks, R.string.encryption, policy.getStorageEncryptionStatus()
                == DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE_PER_USER,
                new Intent(Settings.ACTION_SECURITY_SETTINGS));
        if (isPowerButtonOn()) {
            addCheck(checks, R.string.gesture_on,
                    Settings.Secure.getInt(getContentResolver(), GESTURE_ENABLED, 1) != 0,
                    new Intent("android.settings.EMERGENCY_SETTINGS"));
        }
    }

    private void addSystemChecks(LinearLayout checks) {
        addCheck(checks, R.string.verified, SystemState.isVerified(),
                () -> new AlertDialog.Builder(this)
                        .setMessage(R.string.bootloader_unlocked)
                        .setPositiveButton(android.R.string.ok, null)
                        .show());
        addCheck(checks, R.string.patched, SystemState.isPatched(LocalDate.now()),
                new Intent("android.settings.SYSTEM_UPDATE_SETTINGS"));
        // Switching the developer options off ends USB debugging too.
        addCheck(checks, R.string.developer_off, isOff(Settings.Global.DEVELOPMENT_SETTINGS_ENABLED)
                && isOff(Settings.Global.ADB_ENABLED),
                new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
    }

    private boolean isPowerButtonOn() {
        return getPackageManager().getComponentEnabledSetting(powerButtonTarget())
                != PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
    }

    private ComponentName powerButtonTarget() {
        return new ComponentName(this, PanicActivity.class);
    }

    private boolean isOff(String setting) {
        return Settings.Global.getInt(getContentResolver(), setting, 0) == 0;
    }

    private void addCheck(LinearLayout list, int label, boolean good, Intent repair) {
        addCheck(list, label, good, () -> {
            try {
                startActivity(repair);
            } catch (ActivityNotFoundException e) {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            }
        });
    }

    private void addCheck(LinearLayout list, int label, boolean good, Runnable repair) {
        View row = getLayoutInflater().inflate(R.layout.check, list, false);
        row.<TextView>findViewById(R.id.label).setText(label);
        ImageView mark = row.findViewById(R.id.mark);
        mark.setImageResource(good ? R.drawable.good : R.drawable.bad);
        row.setStateDescription(getString(good ? R.string.good : R.string.repair));
        row.findViewById(R.id.repair).setVisibility(good ? View.GONE : View.VISIBLE);
        row.setClickable(!good);
        if (!good) {
            row.setOnClickListener(v -> repair.run());
        }
        list.addView(row);
    }

    private void bindPowerButton(boolean available) {
        Switch view = findViewById(R.id.power_button);
        view.setEnabled(available);
        view.setChecked(isPowerButtonOn());
        view.setOnCheckedChangeListener((button, on) -> {
            getPackageManager().setComponentEnabledSetting(powerButtonTarget(),
                    on ? PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
                            : PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP);
            showChecks();
        });
    }

    /** The answer to the system's question is only known after coming back from it. */
    private void bindWrongPassword() {
        Switch view = findViewById(R.id.wrong_password);
        view.setEnabled(Panic.isAvailable(this));
        view.setOnCheckedChangeListener(null);
        view.setChecked(PasswordWatch.isOn(this));
        view.setOnCheckedChangeListener((button, on) -> {
            if (on) {
                startActivity(PasswordWatch.ask(this));
            } else {
                PasswordWatch.turnOff(this);
            }
        });
    }

    private void bind(int id, String name, boolean available) {
        Switch view = findViewById(id);
        view.setEnabled(available);
        view.setChecked(preferences.get(name));
        view.setOnCheckedChangeListener((button, on) -> preferences.set(name, on));
    }
}

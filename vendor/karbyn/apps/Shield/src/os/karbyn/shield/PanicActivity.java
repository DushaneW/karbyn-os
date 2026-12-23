package os.karbyn.shield;

import android.app.Activity;
import android.os.Bundle;

/**
 * Started by the system after five quick presses of the power button, also while the phone is
 * locked. Disabled in the manifest until it is switched on.
 */
public final class PanicActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (Panic.isAvailable(this)) {
            Panic.trigger(this, new Preferences(this).get(Preferences.POWER_OFF));
        }
        finish();
    }
}

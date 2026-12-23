package os.karbyn.shield;

import android.content.Context;
import android.content.SharedPreferences;

final class Preferences {
    static final String CABLE = "cable";
    static final String SIM = "sim";
    static final String POWER_OFF = "power-off";

    private final SharedPreferences values;

    Preferences(Context context) {
        values = context.getSharedPreferences("shield", Context.MODE_PRIVATE);
    }

    /**
     * Only what does not get in the way is on from the start. With CABLE every night on a charger
     * would end in a restart, and before the next unlock no message comes in.
     */
    boolean get(String name) {
        return values.getBoolean(name, SIM.equals(name));
    }

    void set(String name, boolean on) {
        values.edit().putBoolean(name, on).apply();
    }
}

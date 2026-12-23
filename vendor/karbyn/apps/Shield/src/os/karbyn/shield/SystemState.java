package os.karbyn.shield;

import android.os.Build;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/**
 * What the system says about itself. A system under foreign control can lie here. Proof needs a
 * second device and the Auditor app.
 */
final class SystemState {
    private static final int PATCH_DAYS = 45;

    private SystemState() {}

    /** The bootloader is locked and has checked that nobody changed the system. */
    static boolean isVerified() {
        String state = property("ro.boot.verifiedbootstate");
        // Yellow means verified with the key of the system's maker instead of the phone's.
        return "1".equals(property("ro.boot.flash.locked"))
                && ("green".equals(state) || "yellow".equals(state));
    }

    /** Emulators have no bootloader to lock and cannot do without USB debugging. */
    static boolean isEmulator() {
        return "1".equals(property("ro.boot.qemu"));
    }

    /** Patches come out every month. */
    static boolean isPatched(LocalDate today) {
        try {
            return LocalDate.parse(Build.VERSION.SECURITY_PATCH).plusDays(PATCH_DAYS).isAfter(today);
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    /** Part of the system API, which the public SDK leaves out. */
    private static String property(String name) {
        try {
            return (String) Class.forName("android.os.SystemProperties")
                    .getMethod("get", String.class).invoke(null, name);
        } catch (ReflectiveOperationException e) {
            return "";
        }
    }
}

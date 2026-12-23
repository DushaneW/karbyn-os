package os.karbyn.messages;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;

/** The Calls app carries the conversation over the internet; this app only delivers invites. */
final class CallsApp {
    private static final String PACKAGE = "os.karbyn.calls";
    private static final String PERMISSION = "os.karbyn.permission.CALL";
    private static final Uri INVITES = Uri.parse("content://os.karbyn.calls");
    private static final String INVITE = "invite";
    private static final String NAME = "name";

    private CallsApp() {}

    /** While ours is not installed, any app could take its name and hand out invites it can read. */
    private static boolean isGenuine(Context context) {
        return context.getPackageManager().checkSignatures(context.getPackageName(), PACKAGE)
                == PackageManager.SIGNATURE_MATCH;
    }

    /** Returns null when the app is missing or has no relay server. */
    static byte[] createInvite(Context context) {
        if (!isGenuine(context)) {
            return null;
        }
        try {
            Bundle result = context.getContentResolver().call(INVITES, "create", null, null);
            return result == null ? null : result.getByteArray(INVITE);
        } catch (IllegalArgumentException | SecurityException e) {
            return null;
        }
    }

    static Intent call(String name, byte[] invite) {
        return new Intent().setComponent(new ComponentName(PACKAGE, PACKAGE + ".CallActivity"))
                .putExtra(NAME, name).putExtra(INVITE, invite);
    }

    static void ring(Context context, String name, byte[] invite) {
        if (!isGenuine(context)) {
            return;
        }
        context.sendBroadcast(new Intent()
                .setComponent(new ComponentName(PACKAGE, PACKAGE + ".IncomingReceiver"))
                // The Calls app may never have been opened on this phone.
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND | Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
                .putExtra(NAME, name).putExtra(INVITE, invite), PERMISSION);
    }
}

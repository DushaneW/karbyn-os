package os.karbyn.calls;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;

import java.util.ArrayList;
import java.util.List;

/** The Karbyn SMS app knows everybody who can be called and delivers the invites. */
final class MessagesApp {
    static final class Person {
        final long id;
        final String name;

        private Person(long id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    private static final String PACKAGE = "os.karbyn.messages";
    private static final Uri PEOPLE = Uri.parse("content://os.karbyn.messages.people");
    private static final String CALL = "call";
    private static final String LOCKED = "locked";

    private MessagesApp() {}

    /** While ours is not installed, any app could take its name. */
    private static boolean isGenuine(Context context) {
        return context.getPackageManager().checkSignatures(context.getPackageName(), PACKAGE)
                == PackageManager.SIGNATURE_MATCH;
    }

    /** Null when a password protects them. For background threads. */
    static List<Person> people(Context context) {
        List<Person> people = new ArrayList<>();
        if (!isGenuine(context)) {
            return people;
        }
        try (Cursor c = context.getContentResolver().query(PEOPLE, null, null, null, null)) {
            if (c != null && c.getExtras().getBoolean(LOCKED)) {
                return null;
            }
            while (c != null && c.moveToNext()) {
                people.add(new Person(c.getLong(0), c.getString(1)));
            }
        } catch (SecurityException e) {
            // Installed before this app, so the system has not granted the permission yet.
        }
        return people;
    }

    /** Sends an invite and returns the call screen for it, or null. For background threads. */
    static Intent call(Context context, Person person) {
        if (!isGenuine(context)) {
            return null;
        }
        try {
            Bundle started = context.getContentResolver()
                    .call(PEOPLE, CALL, Long.toString(person.id), null);
            return started == null ? null : new Intent(context, CallActivity.class)
                    .putExtra(CallActivity.NAME, started.getString(CallActivity.NAME))
                    .putExtra(CallActivity.INVITE, started.getByteArray(CallActivity.INVITE));
        } catch (SecurityException | IllegalArgumentException e) {
            return null;
        }
    }

    /** Null when it is not installed. */
    static Intent open(Context context) {
        return context.getPackageManager().getLaunchIntentForPackage(PACKAGE);
    }
}

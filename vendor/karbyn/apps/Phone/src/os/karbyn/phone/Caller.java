package os.karbyn.phone;

import android.content.Context;
import android.net.Uri;
import android.telecom.Call;

import os.karbyn.people.People;

/** Who is on the other side. */
final class Caller {
    private Caller() {}

    /** Null when the number is hidden. */
    static String number(Call call) {
        Uri handle = call.getDetails().getHandle();
        String number = handle == null ? null : handle.getSchemeSpecificPart();
        return number == null || number.isEmpty() ? null : number;
    }

    /** From the address book, never what the network claims. Null for strangers. */
    static String name(Context context, Call call) {
        return People.nameOf(context, number(call));
    }

    static String title(Context context, Call call) {
        String name = name(context, call);
        String number = number(call);
        return name != null ? name : number != null ? number : context.getString(R.string.unknown);
    }
}

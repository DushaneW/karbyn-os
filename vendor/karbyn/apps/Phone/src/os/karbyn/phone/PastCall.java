package os.karbyn.phone;

import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.provider.CallLog;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import os.karbyn.people.People;

/** One entry of the call history. */
final class PastCall {
    private static final int LIMIT = 300;

    final long id;
    /** Null when it was hidden. */
    final String number;
    /** Null for strangers. */
    final String name;
    final int type;
    final long time;

    private PastCall(long id, String number, String name, int type, long time) {
        this.id = id;
        this.number = number;
        this.name = name;
        this.type = type;
        this.time = time;
    }

    /** Newest first. For background threads. */
    static List<PastCall> load(Context context) {
        List<PastCall> calls = new ArrayList<>();
        Map<String, String> names = new HashMap<>();
        try (Cursor c = context.getContentResolver().query(
                CallLog.Calls.CONTENT_URI.buildUpon().appendQueryParameter(
                        CallLog.Calls.LIMIT_PARAM_KEY, Integer.toString(LIMIT)).build(),
                new String[] {CallLog.Calls._ID, CallLog.Calls.NUMBER, CallLog.Calls.TYPE,
                        CallLog.Calls.DATE}, null, null, CallLog.Calls.DEFAULT_SORT_ORDER)) {
            while (c != null && c.moveToNext()) {
                String number = c.getString(1);
                if (number != null && number.isEmpty()) {
                    number = null;
                }
                if (number != null && !names.containsKey(number)) {
                    names.put(number, People.nameOf(context, number));
                }
                calls.add(new PastCall(c.getLong(0), number, names.get(number), c.getInt(2), c.getLong(3)));
            }
        } catch (SecurityException e) {
            // Not the phone app yet.
        }
        return calls;
    }

    void delete(Context context) {
        context.getContentResolver().delete(
                ContentUris.withAppendedId(CallLog.Calls.CONTENT_URI, id), null, null);
    }
}

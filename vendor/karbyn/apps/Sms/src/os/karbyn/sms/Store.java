package os.karbyn.sms;

import android.app.PendingIntent;
import android.app.role.RoleManager;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.Telephony;
import android.telephony.SmsManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import os.karbyn.people.People;

/** The SMS that Android keeps for all apps. For background threads. */
final class Store {
    private static final int SHORTEST_ENCRYPTED = 40;

    private Store() {}

    /** Only the default SMS app may send, receive and delete. */
    static boolean isDefault(Context context) {
        return context.getSystemService(RoleManager.class).isRoleHeld(RoleManager.ROLE_SMS);
    }

    /** SMS of the Karbyn SMS app, which shows them decrypted. */
    static boolean isEncrypted(String text) {
        return text.startsWith("%1") && text.length() >= SHORTEST_ENCRYPTED && text.indexOf(' ') < 0;
    }

    /** Newest first. */
    static List<Conversation> conversations(Context context) {
        Map<Long, Conversation> found = new LinkedHashMap<>();
        try (Cursor c = context.getContentResolver().query(Telephony.Sms.CONTENT_URI,
                new String[] {Telephony.Sms.THREAD_ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY,
                        Telephony.Sms.DATE, Telephony.Sms.READ, Telephony.Sms.TYPE},
                null, null, Telephony.Sms.DATE + " DESC")) {
            while (c != null && c.moveToNext()) {
                String text = c.getString(2);
                if (c.getString(1) == null || text == null || isEncrypted(text)
                        || c.getInt(5) == Telephony.Sms.MESSAGE_TYPE_DRAFT) {
                    continue;
                }
                Conversation conversation = found.get(c.getLong(0));
                if (conversation == null) {
                    conversation = new Conversation(c.getLong(0), c.getString(1));
                    conversation.name = People.nameOf(context, conversation.number);
                    conversation.newest = text;
                    conversation.time = c.getLong(3);
                    found.put(conversation.thread, conversation);
                }
                conversation.unread += c.getInt(4) == 0 ? 1 : 0;
            }
        }
        return new ArrayList<>(found.values());
    }

    /** Oldest first. */
    static List<Sms> messages(Context context, long thread) {
        List<Sms> messages = new ArrayList<>();
        try (Cursor c = context.getContentResolver().query(Telephony.Sms.CONTENT_URI,
                new String[] {Telephony.Sms._ID, Telephony.Sms.BODY, Telephony.Sms.DATE,
                        Telephony.Sms.TYPE}, Telephony.Sms.THREAD_ID + " = ?",
                new String[] {Long.toString(thread)}, Telephony.Sms.DATE)) {
            while (c != null && c.moveToNext()) {
                String text = c.getString(1);
                if (text != null && !isEncrypted(text)
                        && c.getInt(3) != Telephony.Sms.MESSAGE_TYPE_DRAFT) {
                    messages.add(new Sms(c.getLong(0), text, c.getLong(2), c.getInt(3)));
                }
            }
        }
        return messages;
    }

    static void markRead(Context context, long thread) {
        ContentValues read = new ContentValues();
        read.put(Telephony.Sms.READ, 1);
        read.put(Telephony.Sms.SEEN, 1);
        context.getContentResolver().update(Telephony.Sms.CONTENT_URI, read,
                Telephony.Sms.THREAD_ID + " = ? AND " + Telephony.Sms.READ + " = 0",
                new String[] {Long.toString(thread)});
    }

    static void saveReceived(Context context, String number, String text, long sent) {
        ContentValues values = values(number, text, Telephony.Sms.MESSAGE_TYPE_INBOX);
        values.put(Telephony.Sms.DATE_SENT, sent);
        // Encrypted ones are not shown here, so nobody could mark them as read.
        values.put(Telephony.Sms.READ, isEncrypted(text) ? 1 : 0);
        context.getContentResolver().insert(Telephony.Sms.CONTENT_URI, values);
    }

    static void send(Context context, String number, String text) {
        Uri row = context.getContentResolver().insert(Telephony.Sms.CONTENT_URI,
                values(number, text, Telephony.Sms.MESSAGE_TYPE_OUTBOX));
        if (row == null) {
            return;
        }
        SmsManager manager = context.getSystemService(SmsManager.class);
        ArrayList<String> parts = manager.divideMessage(text);
        PendingIntent result = PendingIntent.getBroadcast(context, 0,
                new Intent(context, SentReceiver.class).setData(row), PendingIntent.FLAG_IMMUTABLE);
        try {
            manager.sendMultipartTextMessage(number, null, parts,
                    new ArrayList<>(Collections.nCopies(parts.size(), result)), null);
        } catch (SecurityException | IllegalArgumentException e) {
            setType(context, row, Telephony.Sms.MESSAGE_TYPE_FAILED);
        }
    }

    /** Called once for every part of a long message: one lost part spoils all of it. */
    static void setSendResult(Context context, Uri row, boolean sent) {
        if (!sent) {
            setType(context, row, Telephony.Sms.MESSAGE_TYPE_FAILED);
            return;
        }
        ContentValues values = new ContentValues();
        values.put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_SENT);
        context.getContentResolver().update(row, values, Telephony.Sms.TYPE + " = "
                + Telephony.Sms.MESSAGE_TYPE_OUTBOX, null);
    }

    static void delete(Context context, Sms message) {
        context.getContentResolver().delete(ContentUris.withAppendedId(
                Telephony.Sms.CONTENT_URI, message.id), null, null);
    }

    static void deleteConversation(Context context, long thread) {
        context.getContentResolver().delete(ContentUris.withAppendedId(
                Telephony.Threads.CONTENT_URI, thread), null, null);
    }

    private static void setType(Context context, Uri row, int type) {
        ContentValues values = new ContentValues();
        values.put(Telephony.Sms.TYPE, type);
        ContentResolver resolver = context.getContentResolver();
        resolver.update(row, values, null, null);
    }

    private static ContentValues values(String number, String text, int type) {
        ContentValues values = new ContentValues();
        values.put(Telephony.Sms.ADDRESS, number);
        values.put(Telephony.Sms.BODY, text);
        values.put(Telephony.Sms.DATE, System.currentTimeMillis());
        values.put(Telephony.Sms.TYPE, type);
        values.put(Telephony.Sms.READ, 1);
        values.put(Telephony.Sms.SEEN, 1);
        return values;
    }
}

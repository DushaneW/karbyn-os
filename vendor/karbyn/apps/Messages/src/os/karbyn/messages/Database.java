package os.karbyn.messages;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import os.karbyn.common.KeyValueStore;
import os.karbyn.lock.Sealer;
import os.karbyn.messages.protocol.History;

/**
 * Contacts, messages and protocol keys. Everything readable is sealed with a key from the hardware
 * keystore. With an app password the messages are sealed with the history key instead, while the
 * rest stays available, so that the locked app can receive messages and ring.
 */
final class Database extends SQLiteOpenHelper implements KeyValueStore {
    private static final String NAME = "messages.db";
    private static final String WRAPPED_KEY = "wrapped-key";
    private static final String BODY = "message";
    /** History key and private key, wrapped with the password. */
    private static final String LOCK = "lock";
    private static final String INCOMING_KEY = "incoming";

    // How a message is sealed. Stored in the database, so the values must not change.
    private static final int WITH_DEVICE_KEY = 0;
    private static final int WITH_HISTORY_KEY = 1;
    /** Received while locked; sealed again with the history key at the next unlock. */
    private static final int WITH_PUBLIC_KEY = 2;

    private final Sealer sealer;
    /** Null while locked and without a password. */
    private History history;

    Database(Context context) {
        super(context, NAME, null, 2);
        SQLiteDatabase db = getWritableDatabase();
        try {
            byte[] wrapped = blob("SELECT value FROM keys WHERE name = ?", WRAPPED_KEY);
            if (wrapped == null) {
                wrapped = Sealer.createWrappedKey();
                ContentValues row = new ContentValues();
                row.put("name", WRAPPED_KEY);
                row.put("value", wrapped);
                db.insertOrThrow("keys", null, row);
            }
            sealer = Sealer.open(wrapped);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void onConfigure(SQLiteDatabase db) {
        db.setForeignKeyConstraintsEnabled(true);
        // Overwrites deleted rows, which include used keys.
        try (Cursor cursor = db.rawQuery("PRAGMA secure_delete = ON", null)) {
            cursor.moveToFirst();
        }
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE keys (name TEXT PRIMARY KEY, value BLOB NOT NULL)");
        db.execSQL("CREATE TABLE contacts (id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + " peer TEXT NOT NULL UNIQUE, name BLOB NOT NULL, number BLOB NOT NULL,"
                + " confirmed INTEGER NOT NULL, unread INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE messages (id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + " contact INTEGER NOT NULL REFERENCES contacts (id) ON DELETE CASCADE,"
                + " time INTEGER NOT NULL, state INTEGER NOT NULL, body BLOB NOT NULL,"
                + " seal INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE INDEX messages_contact ON messages (contact, id)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("ALTER TABLE messages ADD COLUMN seal INTEGER NOT NULL DEFAULT 0");
    }

    @Override
    public byte[] get(String key) {
        byte[] sealed = blob("SELECT value FROM keys WHERE name = ?", key);
        return sealed == null ? null : sealer.open(key, sealed);
    }

    @Override
    public void put(String key, byte[] value) {
        ContentValues row = new ContentValues();
        row.put("name", key);
        row.put("value", sealer.seal(key, value));
        getWritableDatabase().insertWithOnConflict("keys", null, row, SQLiteDatabase.CONFLICT_REPLACE);
    }

    @Override
    public void delete(String key) {
        getWritableDatabase().delete("keys", "name = ?", new String[] {key});
    }

    List<Contact> contacts() {
        List<Contact> contacts = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT id, peer, name, number, confirmed,"
                + " unread FROM contacts ORDER BY (SELECT max(id) FROM messages"
                + " WHERE contact = contacts.id) DESC, id DESC", null)) {
            while (c.moveToNext()) {
                String peer = c.getString(1);
                contacts.add(new Contact(c.getLong(0), peer, sealer.openText("name/" + peer, c.getBlob(2)),
                        sealer.openText("number/" + peer, c.getBlob(3)), c.getInt(4) != 0, c.getInt(5)));
            }
        }
        return contacts;
    }

    /** Adds a person, or updates the one given by replaced and keeps its messages. */
    long saveContact(Contact replaced, String peer, String name, String number, boolean confirmed) {
        ContentValues row = new ContentValues();
        row.put("peer", peer);
        row.put("name", sealer.sealText("name/" + peer, name));
        row.put("number", sealer.sealText("number/" + peer, number));
        row.put("confirmed", confirmed);
        if (replaced == null) {
            return getWritableDatabase().insertOrThrow("contacts", null, row);
        }
        getWritableDatabase().update("contacts", row, "id = ?", id(replaced.id));
        return replaced.id;
    }

    void setConfirmed(long contact) {
        ContentValues row = new ContentValues();
        row.put("confirmed", true);
        getWritableDatabase().update("contacts", row, "id = ?", id(contact));
    }

    void addUnread(long contact) {
        getWritableDatabase().execSQL("UPDATE contacts SET unread = unread + 1 WHERE id = ?",
                new Object[] {contact});
    }

    boolean clearUnread(long contact) {
        ContentValues row = new ContentValues();
        row.put("unread", 0);
        return getWritableDatabase().update("contacts", row, "id = ? AND unread > 0", id(contact)) > 0;
    }

    void deleteContact(long contact) {
        getWritableDatabase().delete("contacts", "id = ?", id(contact));
    }

    List<Message> messages(long contact) {
        List<Message> messages = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT id, time, state, body, seal FROM messages WHERE contact = ? ORDER BY id",
                id(contact))) {
            while (c.moveToNext()) {
                byte[] text = open(c.getInt(4), contact, c.getBlob(3));
                messages.add(text == null
                        ? new Message(c.getLong(0), c.getLong(1), Message.UNREADABLE, "")
                        : new Message(c.getLong(0), c.getLong(1), c.getInt(2),
                                new String(text, StandardCharsets.UTF_8)));
            }
        }
        return messages;
    }

    /** State of the newest message, or -1. */
    int lastState(long contact) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT state FROM messages"
                + " WHERE contact = ? ORDER BY id DESC LIMIT 1", id(contact))) {
            return c.moveToFirst() ? c.getInt(0) : -1;
        }
    }

    long addMessage(long contact, int state, String text) {
        ContentValues row = new ContentValues();
        row.put("contact", contact);
        row.put("time", System.currentTimeMillis());
        row.put("state", state);
        int seal = !hasPassword() ? WITH_DEVICE_KEY : history != null ? WITH_HISTORY_KEY : WITH_PUBLIC_KEY;
        row.put("seal", seal);
        row.put("body", seal(seal, contact, text.getBytes(StandardCharsets.UTF_8)));
        return getWritableDatabase().insertOrThrow("messages", null, row);
    }

    /** A message has one result per SMS part; a failed part is final. */
    void setSendResult(long message, boolean sent) {
        ContentValues row = new ContentValues();
        row.put("state", sent ? Message.SENT : Message.FAILED);
        getWritableDatabase().update("messages", row, "id = ? AND state != " + Message.FAILED,
                id(message));
    }

    void deleteMessage(long message) {
        getWritableDatabase().delete("messages", "id = ?", id(message));
    }

    boolean hasPassword() {
        return blob("SELECT value FROM keys WHERE name = ?", LOCK) != null;
    }

    boolean isLocked() {
        return history == null && hasPassword();
    }

    /** Also checks the password when already unlocked. Slow on purpose. */
    boolean unlock(char[] password) {
        try {
            History opened = History.open(get(LOCK), password);
            if (opened == null) {
                return false;
            }
            if (history != null) {
                opened.destroy();
                return true;
            }
            history = opened;
            sealAgain(WITH_PUBLIC_KEY, WITH_HISTORY_KEY);
            return true;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Sets the first password or, when unlocked, replaces it. */
    void setPassword(char[] password) {
        try {
            if (history != null) {
                put(LOCK, history.wrap(password));
                return;
            }
            if (hasPassword()) {
                throw new IllegalStateException("locked");
            }
            History.Created created = History.create(password);
            history = created.history;
            put(LOCK, created.wrapped);
            put(INCOMING_KEY, created.publicKey);
            sealAgain(WITH_DEVICE_KEY, WITH_HISTORY_KEY);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    void removePassword() {
        sealAgain(WITH_HISTORY_KEY, WITH_DEVICE_KEY);
        dropKeys();
    }

    /** Without the password the messages are lost, but people and their keys stay. */
    void deleteHistory() {
        getWritableDatabase().delete("messages", null, null);
        ContentValues row = new ContentValues();
        row.put("unread", 0);
        getWritableDatabase().update("contacts", row, null, null);
        dropKeys();
    }

    private void dropKeys() {
        delete(LOCK);
        delete(INCOMING_KEY);
        if (history != null) {
            history.destroy();
            history = null;
        }
    }

    private void sealAgain(int from, int to) {
        SQLiteDatabase db = getWritableDatabase();
        try (Cursor c = db.rawQuery("SELECT id, contact, body FROM messages WHERE seal = " + from, null)) {
            while (c.moveToNext()) {
                byte[] text = open(from, c.getLong(1), c.getBlob(2));
                ContentValues row = new ContentValues();
                if (text == null) {
                    row.put("state", Message.UNREADABLE);
                    text = new byte[0];
                }
                row.put("seal", to);
                row.put("body", seal(to, c.getLong(1), text));
                Arrays.fill(text, (byte) 0);
                db.update("messages", row, "id = ?", id(c.getLong(0)));
            }
        }
    }

    private byte[] seal(int seal, long contact, byte[] text) {
        try {
            switch (seal) {
                case WITH_HISTORY_KEY:
                    return history.seal(context(contact), text);
                case WITH_PUBLIC_KEY:
                    return History.sealIncoming(get(INCOMING_KEY), context(contact), text);
                default:
                    return sealer.seal(BODY, text);
            }
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Returns null for a damaged message. */
    private byte[] open(int seal, long contact, byte[] sealed) {
        try {
            switch (seal) {
                case WITH_HISTORY_KEY:
                    return history.open(context(contact), sealed);
                case WITH_PUBLIC_KEY:
                    return history.openIncoming(context(contact), sealed);
                default:
                    return sealer.open(BODY, sealed);
            }
        } catch (GeneralSecurityException e) {
            return null;
        }
    }

    private static String context(long contact) {
        return BODY + "/" + contact;
    }

    private byte[] blob(String query, String argument) {
        try (Cursor cursor = getReadableDatabase().rawQuery(query, new String[] {argument})) {
            return cursor.moveToFirst() ? cursor.getBlob(0) : null;
        }
    }

    private static String[] id(long id) {
        return new String[] {Long.toString(id)};
    }
}

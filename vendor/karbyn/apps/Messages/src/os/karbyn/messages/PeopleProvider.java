package os.karbyn.messages;

import android.Manifest;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

import os.karbyn.lock.Lock;
import os.karbyn.lock.LockedApp;

/**
 * Shows the Calls app who can be called and sends its invites. Only apps with our key have access.
 * With an app password it tells nothing, because the Calls app does not ask for the password.
 */
public final class PeopleProvider extends ContentProvider {
    private static final String TAG = "KarbynMessages";
    private static final long PATIENCE_SECONDS = 10;
    // Also used by the Calls app.
    private static final String CALL = "call";
    private static final String NAME = "name";
    private static final String INVITE = "invite";
    private static final String LOCKED = "locked";

    @Override
    public Cursor query(Uri uri, String[] columns, String where, String[] arguments, String order) {
        MatrixCursor people = new MatrixCursor(new String[] {"_id", NAME});
        if (hasPassword()) {
            Bundle extras = new Bundle();
            extras.putBoolean(LOCKED, true);
            people.setExtras(extras);
            return people;
        }
        List<Contact> contacts = await(result -> Repository.get(getContext()).contacts(result));
        if (contacts != null) {
            for (Contact contact : contacts) {
                if (contact.confirmed) {
                    people.addRow(new Object[] {contact.id, contact.name});
                }
            }
        }
        return people;
    }

    /** Sends an invite to the person with this number. Returns null when that is not possible. */
    @Override
    public Bundle call(String method, String person, Bundle extras) {
        if (!CALL.equals(method) || getContext().checkSelfPermission(Manifest.permission.SEND_SMS)
                != PackageManager.PERMISSION_GRANTED || hasPassword()) {
            return null;
        }
        long id = Long.parseLong(person);
        Contact contact = await(result -> Repository.get(getContext()).contact(id, result));
        if (contact == null || !contact.confirmed) {
            return null;
        }
        byte[] invite = await(result -> Repository.get(getContext()).call(id, result));
        if (invite == null) {
            return null;
        }
        Bundle started = new Bundle();
        started.putString(NAME, contact.name);
        started.putByteArray(INVITE, invite);
        return started;
    }

    private boolean hasPassword() {
        Lock.State state = await(result -> Repository.get(getContext()).state(result));
        return state == null || state.hasPassword;
    }

    /** The repository answers on the main thread, but callers wait on their own. */
    private <T> T await(Consumer<Consumer<T>> question) {
        CompletableFuture<T> answer = new CompletableFuture<>();
        new Handler(Looper.getMainLooper()).post(() -> question.accept(value -> {
            answer.complete(value);
            LockedApp.of(getContext()).lockIfHidden();
        }));
        try {
            return answer.get(PATIENCE_SECONDS, TimeUnit.SECONDS);
        } catch (ExecutionException | TimeoutException e) {
            Log.w(TAG, "no answer in time");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return null;
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public String getType(Uri uri) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int delete(Uri uri, String where, String[] arguments) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int update(Uri uri, ContentValues values, String where, String[] arguments) {
        throw new UnsupportedOperationException();
    }
}

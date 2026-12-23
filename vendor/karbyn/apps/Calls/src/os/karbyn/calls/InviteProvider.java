package os.karbyn.calls;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;

import os.karbyn.calls.core.Invite;
import os.karbyn.calls.core.Relay;

/** Creates invites for the Messages app, which sends them. Only apps with our key have access. */
public final class InviteProvider extends ContentProvider {
    @Override
    public Bundle call(String method, String argument, Bundle extras) {
        Relay relay = new Settings(getContext()).chooseRelay();
        Bundle result = new Bundle();
        if (relay != null) {
            result.putByteArray(CallActivity.INVITE,
                    Invite.create(relay, System.currentTimeMillis()).encode());
        }
        return result;
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] columns, String where, String[] arguments, String order) {
        throw new UnsupportedOperationException();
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

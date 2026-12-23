package os.karbyn.notes;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

import os.karbyn.notes.store.NoteStore;

/** Lets the camera app write one picture into this app. */
public final class CameraFile extends ContentProvider {
    private static final String AUTHORITY = "os.karbyn.notes.camera";

    static Uri create(Context context) {
        directory(context).mkdirs();
        return new Uri.Builder().scheme("content").authority(AUTHORITY)
                .appendPath(NoteStore.newId()).build();
    }

    static boolean isOurs(Uri uri) {
        return AUTHORITY.equals(uri.getAuthority());
    }

    static File file(Context context, Uri uri) throws FileNotFoundException {
        String name = uri.getLastPathSegment();
        if (name == null || !name.matches("[0-9a-f]+")) {
            throw new FileNotFoundException();
        }
        return new File(directory(context), name);
    }

    /** Pictures of an interrupted import. */
    static void deleteAll(Context context) {
        File[] files = directory(context).listFiles();
        for (File file : files == null ? new File[0] : files) {
            file.delete();
        }
    }

    private static File directory(Context context) {
        return new File(context.getCacheDir(), "camera");
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        return ParcelFileDescriptor.open(file(getContext(), uri), ParcelFileDescriptor.parseMode(mode));
    }

    @Override
    public String getType(Uri uri) {
        return "image/jpeg";
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] arguments,
            String order) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] arguments) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int delete(Uri uri, String selection, String[] arguments) {
        throw new UnsupportedOperationException();
    }
}

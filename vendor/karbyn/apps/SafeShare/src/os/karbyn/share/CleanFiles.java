package os.karbyn.share;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** Hands the cleaned copies to the app that the user picks, read only. */
public final class CleanFiles extends ContentProvider {
    private static final String AUTHORITY = "os.karbyn.share.files";
    private static final long KEPT_MILLIS = TimeUnit.HOURS.toMillis(1);

    /** A new directory, so that names can be simple and copies never mix. */
    static File createDirectory(Context context) {
        File directory = new File(root(context), UUID.randomUUID().toString());
        directory.mkdirs();
        return directory;
    }

    /** The receiving app may still be reading younger copies. */
    static void deleteOld(Context context) {
        File[] directories = root(context).listFiles();
        for (File directory : directories == null ? new File[0] : directories) {
            if (System.currentTimeMillis() - directory.lastModified() > KEPT_MILLIS) {
                File[] files = directory.listFiles();
                for (File file : files == null ? new File[0] : files) {
                    file.delete();
                }
                directory.delete();
            }
        }
    }

    static Uri uri(File file) {
        return new Uri.Builder().scheme("content").authority(AUTHORITY)
                .appendPath(file.getParentFile().getName()).appendPath(file.getName()).build();
    }

    static boolean isOurs(Uri uri) {
        return AUTHORITY.equals(uri.getAuthority());
    }

    private static File root(Context context) {
        return new File(context.getCacheDir(), "clean");
    }

    private File file(Uri uri) throws FileNotFoundException {
        List<String> path = uri.getPathSegments();
        if (path.size() != 2 || path.get(0).contains("..") || path.get(0).contains("/")
                || path.get(1).contains("..") || path.get(1).contains("/")) {
            throw new FileNotFoundException();
        }
        return new File(new File(root(getContext()), path.get(0)), path.get(1));
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!"r".equals(mode)) {
            throw new FileNotFoundException("read only");
        }
        return ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public String getType(Uri uri) {
        String name = String.valueOf(uri.getLastPathSegment());
        return MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(name.substring(name.lastIndexOf('.') + 1));
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] arguments,
            String order) {
        String[] columns = projection != null ? projection
                : new String[] {OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor cursor = new MatrixCursor(columns, 1);
        try {
            File file = file(uri);
            MatrixCursor.RowBuilder row = cursor.newRow();
            for (String column : columns) {
                row.add(OpenableColumns.DISPLAY_NAME.equals(column) ? file.getName()
                        : OpenableColumns.SIZE.equals(column) ? (Object) file.length() : null);
            }
        } catch (FileNotFoundException e) {
            return null;
        }
        return cursor;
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

package os.karbyn.notes;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.SystemClock;
import android.util.Log;
import android.util.Size;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

import os.karbyn.common.Attempts;
import os.karbyn.lock.Lock;
import os.karbyn.lock.Sealer;
import os.karbyn.lock.Worker;
import os.karbyn.notes.store.Note;
import os.karbyn.notes.store.NoteStore;

/** The only access to the store. Work runs in the background, results come on the main thread. */
final class Notes implements Lock {
    private static final String TAG = "KarbynNotes";
    private static final int MAX_PHOTO_BYTES = 60 << 20;
    private static final int THUMBNAIL_PIXELS = 400;

    private static Notes instance;

    private final Context context;
    private final Worker worker = new Worker();
    private NoteStore store;

    /** A step that can fail because of a damaged file or a full disk. */
    interface Step<T> {
        T run() throws IOException;
    }

    private Notes(Context context) {
        this.context = context;
    }

    static synchronized Notes get(Context context) {
        if (instance == null) {
            instance = new Notes(context.getApplicationContext());
        }
        return instance;
    }

    @Override
    public void state(Consumer<State> result) {
        run(() -> new State(store.hasPassword(), store.isLocked()), result);
    }

    @Override
    public void unlock(char[] password, Consumer<Long> result) {
        run(() -> Attempts.check(store, password, SystemClock.elapsedRealtime(),
                store::unlock), result);
    }

    @Override
    public void setPassword(char[] password, Runnable done) {
        run(() -> {
            store.setPassword(password);
            Arrays.fill(password, '\0');
            return true;
        }, ignored -> done.run());
    }

    @Override
    public void erase(Runnable done) {
        run(() -> {
            store.erase();
            store = null;
            return true;
        }, ignored -> done.run());
    }

    @Override
    public void close() {
        worker.endProcessWhenIdle();
    }

    @Override
    public void cancelClose() {
        worker.cancelEnd();
    }

    @Override
    public int passwordHint() {
        return R.string.password_hint;
    }

    @Override
    public int eraseQuestion() {
        return R.string.erase_question;
    }

    void list(Consumer<List<Note>> result) {
        run(() -> {
            CameraFile.deleteAll(context);
            return store.notes();
        }, result);
    }

    /** Delivers null when the note is gone. */
    void note(String id, Consumer<Note> result) {
        run(() -> store.note(id), result);
    }

    /** Notes without content are deleted. */
    void save(Note note, String text) {
        run(() -> {
            note.text = text;
            note.time = System.currentTimeMillis();
            if (note.isEmpty()) {
                store.delete(note);
            } else {
                store.save(note);
            }
            return true;
        }, saved -> { });
    }

    void delete(Note note, Runnable done) {
        run(() -> {
            store.delete(note);
            return true;
        }, ignored -> done.run());
    }

    /** Delivers whether it worked. */
    void addPhoto(Note note, Uri source, Consumer<Boolean> result) {
        run(() -> {
            byte[] photo = read(source);
            Bitmap small = decode(photo, THUMBNAIL_PIXELS);
            ByteArrayOutputStream thumbnail = new ByteArrayOutputStream();
            small.compress(Bitmap.CompressFormat.JPEG, 85, thumbnail);
            note.time = System.currentTimeMillis();
            store.addPhoto(note, photo, thumbnail.toByteArray());
            return true;
        }, done -> result.accept(done != null));
    }

    void removePhoto(String note, String photo, Runnable done) {
        run(() -> {
            store.removePhoto(store.note(note), photo);
            return true;
        }, ignored -> done.run());
    }

    void thumbnail(String photo, Consumer<Bitmap> result) {
        run(() -> decode(store.thumbnail(photo), THUMBNAIL_PIXELS), result);
    }

    void photo(String photo, int maxPixels, Consumer<Bitmap> result) {
        run(() -> decode(store.photo(photo), maxPixels), result);
    }

    /** Writes the photo as it was added, no longer encrypted. */
    void export(String photo, Uri target, Consumer<Boolean> result) {
        run(() -> {
            try (OutputStream out = context.getContentResolver().openOutputStream(target)) {
                out.write(store.photo(photo));
            }
            return true;
        }, done -> result.accept(done != null));
    }

    private byte[] read(Uri source) throws IOException {
        if (CameraFile.isOurs(source)) {
            // Our own file: it held the picture in plain text only until now.
            File file = CameraFile.file(context, source);
            byte[] photo = Files.readAllBytes(file.toPath());
            file.delete();
            return photo;
        }
        if (!ContentResolver.SCHEME_CONTENT.equals(source.getScheme())) {
            throw new IOException("unexpected address");
        }
        try (InputStream in = context.getContentResolver().openInputStream(source)) {
            byte[] photo = in.readNBytes(MAX_PHOTO_BYTES);
            if (in.read() != -1) {
                throw new IOException("too large");
            }
            return photo;
        }
    }

    private static Bitmap decode(byte[] photo, int maxPixels) throws IOException {
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(photo)),
                (decoder, info, source) -> {
                    Size size = info.getSize();
                    float scale = Math.min(1,
                            (float) maxPixels / Math.max(size.getWidth(), size.getHeight()));
                    decoder.setTargetSize(Math.max(1, Math.round(size.getWidth() * scale)),
                            Math.max(1, Math.round(size.getHeight() * scale)));
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                });
    }

    /** Delivers null when the step failed. */
    private <T> void run(Step<T> step, Consumer<T> result) {
        worker.run(() -> {
            T value = null;
            try {
                if (store == null) {
                    store = open();
                }
                value = step.run();
            } catch (IOException e) {
                Log.w(TAG, "failed: " + e.getClass().getSimpleName());
            }
            T delivered = value;
            return () -> result.accept(delivered);
        });
    }

    private NoteStore open() throws IOException {
        File directory = new File(context.getFilesDir(), "notes");
        File key = new File(context.getFilesDir(), "device-key");
        try {
            if (!key.exists() || !new File(directory, "key").exists()) {
                Files.write(key.toPath(), Sealer.createWrappedKey());
            }
            Sealer sealer = Sealer.open(Files.readAllBytes(key.toPath()));
            return new NoteStore(directory, new NoteStore.Device() {
                @Override
                public byte[] seal(String context, byte[] plain) {
                    return sealer.seal(context, plain);
                }

                @Override
                public byte[] open(String context, byte[] sealed) {
                    return sealer.open(context, sealed);
                }
            });
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}

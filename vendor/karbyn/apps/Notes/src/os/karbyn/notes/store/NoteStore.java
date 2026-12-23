package os.karbyn.notes.store;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import os.karbyn.common.KeyValueStore;
import os.karbyn.common.SecretBox;

/**
 * Notes and photos, one file each, encrypted with a random key. The key is wrapped with the
 * password and then with a key that never leaves the phone. Without the password only the number
 * and size of the files can be seen.
 */
public final class NoteStore implements KeyValueStore {
    /** Encryption with a key of this phone. */
    public interface Device {
        byte[] seal(String context, byte[] plain);

        byte[] open(String context, byte[] sealed);
    }

    private static final String KEY = "key";
    private static final String NOTE = "note-";
    private static final String PHOTO = "photo-";
    private static final String THUMBNAIL = "thumbnail-";
    private static final int ID_BYTES = 16;

    private final File directory;
    private final Device device;
    /** Null while locked. */
    private byte[] key;

    public NoteStore(File directory, Device device) {
        this.directory = directory;
        this.device = device;
        directory.mkdirs();
    }

    public boolean hasPassword() {
        return new File(directory, KEY).exists();
    }

    public boolean isLocked() {
        return key == null;
    }

    /** Also checks the password when already unlocked. */
    public boolean unlock(char[] password) {
        try {
            byte[] opened = SecretBox.unwrap(get(KEY), password);
            if (opened != null && key == null) {
                key = opened;
            }
            return opened != null;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Sets the first password or, when unlocked, replaces it. */
    public void setPassword(char[] password) {
        if (key == null) {
            if (hasPassword()) {
                throw new IllegalStateException("locked");
            }
            key = SecretBox.random(SecretBox.KEY_BYTES);
        }
        try {
            put(KEY, SecretBox.wrap(key, password));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    public void erase() {
        for (String name : names("")) {
            new File(directory, name).delete();
        }
        if (key != null) {
            Arrays.fill(key, (byte) 0);
            key = null;
        }
    }

    public static String newId() {
        StringBuilder id = new StringBuilder();
        for (byte b : SecretBox.random(ID_BYTES)) {
            id.append(String.format("%02x", b));
        }
        return id.toString();
    }

    /** Newest first. */
    public List<Note> notes() {
        List<Note> notes = new ArrayList<>();
        Set<String> photos = new HashSet<>();
        boolean complete = true;
        for (String name : names(NOTE)) {
            try {
                Note note = note(name.substring(NOTE.length()));
                notes.add(note);
                photos.addAll(note.photos);
            } catch (IOException e) {
                complete = false;
            }
        }
        if (complete) {
            deletePhotosExcept(photos);
        }
        notes.sort((a, b) -> Long.compare(b.time, a.time));
        return notes;
    }

    public Note note(String id) throws IOException {
        return Note.decode(id, open(NOTE + id));
    }

    public void save(Note note) throws IOException {
        seal(NOTE + note.id, note.encode());
    }

    public void delete(Note note) {
        new File(directory, NOTE + note.id).delete();
        for (String photo : note.photos) {
            deletePhoto(photo);
        }
    }

    /** Adds the photo and saves the note. */
    public void addPhoto(Note note, byte[] photo, byte[] thumbnail) throws IOException {
        String id = newId();
        seal(PHOTO + id, photo);
        seal(THUMBNAIL + id, thumbnail);
        note.photos.add(id);
        save(note);
    }

    public void removePhoto(Note note, String id) throws IOException {
        note.photos.remove(id);
        save(note);
        deletePhoto(id);
    }

    public byte[] photo(String id) throws IOException {
        return open(PHOTO + id);
    }

    public byte[] thumbnail(String id) throws IOException {
        return open(THUMBNAIL + id);
    }

    @Override
    public byte[] get(String name) {
        try {
            File file = new File(directory, name);
            return file.exists() ? device.open(name, Files.readAllBytes(file.toPath())) : null;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void put(String name, byte[] value) {
        try {
            write(name, device.seal(name, value));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void delete(String name) {
        new File(directory, name).delete();
    }

    /** Left over when the app was ended between two steps. */
    private void deletePhotosExcept(Set<String> wanted) {
        for (String name : names(PHOTO)) {
            String id = name.substring(PHOTO.length());
            if (!wanted.contains(id)) {
                deletePhoto(id);
            }
        }
    }

    private void deletePhoto(String id) {
        new File(directory, PHOTO + id).delete();
        new File(directory, THUMBNAIL + id).delete();
    }

    private List<String> names(String prefix) {
        List<String> found = new ArrayList<>();
        String[] all = directory.list();
        for (String name : all == null ? new String[0] : all) {
            if (name.startsWith(prefix)) {
                found.add(name);
            }
        }
        return found;
    }

    /** The name is part of the encryption, so files cannot be swapped. */
    private void seal(String name, byte[] plain) throws IOException {
        try {
            write(name, SecretBox.seal(key, name, plain));
        } catch (GeneralSecurityException e) {
            throw new IOException(e);
        }
    }

    private byte[] open(String name) throws IOException {
        try {
            return SecretBox.open(key, name, Files.readAllBytes(new File(directory, name).toPath()));
        } catch (GeneralSecurityException e) {
            throw new IOException(e);
        }
    }

    /** The old content stays until the new one is complete. */
    private void write(String name, byte[] data) throws IOException {
        File next = new File(directory, "next");
        try (FileOutputStream out = new FileOutputStream(next)) {
            out.write(data);
            out.getFD().sync();
        }
        // Dates would tell when something was written.
        next.setLastModified(0);
        Files.move(next.toPath(), new File(directory, name).toPath(),
                StandardCopyOption.REPLACE_EXISTING);
    }
}

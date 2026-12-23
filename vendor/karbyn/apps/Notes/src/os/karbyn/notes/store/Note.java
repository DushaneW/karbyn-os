package os.karbyn.notes.store;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** A text with photos. The photos are stored on their own. */
public final class Note {
    private static final byte VERSION = 1;
    /** Short notes all have the same size, so that it says little about them. */
    private static final int BLOCK_BYTES = 1024;

    public final String id;
    /** Shown on one thread while another one adds to it. */
    public final List<String> photos = new CopyOnWriteArrayList<>();
    public long time;
    public String text = "";

    public Note(String id) {
        this.id = id;
    }

    public boolean isEmpty() {
        return text.trim().isEmpty() && photos.isEmpty();
    }

    byte[] encode() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeByte(VERSION);
        out.writeLong(time);
        byte[] encoded = text.getBytes(StandardCharsets.UTF_8);
        out.writeInt(encoded.length);
        out.write(encoded);
        out.writeInt(photos.size());
        for (String photo : photos) {
            out.writeUTF(photo);
        }
        out.write(new byte[BLOCK_BYTES - bytes.size() % BLOCK_BYTES]);
        return bytes.toByteArray();
    }

    static Note decode(String id, byte[] data) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
        if (in.readByte() != VERSION) {
            throw new IOException("unknown format");
        }
        Note note = new Note(id);
        note.time = in.readLong();
        int length = in.readInt();
        if (length < 0 || length > in.available()) {
            throw new IOException("wrong length");
        }
        byte[] encoded = new byte[length];
        in.readFully(encoded);
        note.text = new String(encoded, StandardCharsets.UTF_8);
        for (int left = in.readInt(); left > 0; left--) {
            note.photos.add(in.readUTF());
        }
        return note;
    }
}

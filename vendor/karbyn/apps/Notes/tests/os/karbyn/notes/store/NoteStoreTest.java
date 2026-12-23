package os.karbyn.notes.store;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;

import os.karbyn.common.Attempts;

public final class NoteStoreTest {
    private static final NoteStore.Device PLAIN = new NoteStore.Device() {
        @Override
        public byte[] seal(String context, byte[] plain) {
            return plain;
        }

        @Override
        public byte[] open(String context, byte[] sealed) {
            return sealed;
        }
    };
    private static int checks;

    public static void main(String[] arguments) throws Exception {
        File directory = Files.createTempDirectory("notes").toFile();
        NoteStore store = new NoteStore(directory, PLAIN);
        check("starts without a password", !store.hasPassword() && store.isLocked());
        store.setPassword("dobre hasło".toCharArray());
        check("open after setting it", store.hasPassword() && !store.isLocked());

        Note first = new Note(NoteStore.newId());
        first.text = "Spotkanie o 7 \ud83d\ude80";
        first.time = 1;
        store.save(first);
        Note second = new Note(NoteStore.newId());
        second.text = "x".repeat(5000);
        second.time = 2;
        byte[] photo = "zdjecie zdjecie".getBytes();
        store.addPhoto(second, photo, "miniatura".getBytes());

        NoteStore again = new NoteStore(directory, PLAIN);
        check("locked after a restart", again.hasPassword() && again.isLocked());
        check("wrong password", !again.unlock("złe hasło 1".toCharArray()) && again.isLocked());
        check("right password", again.unlock("dobre hasło".toCharArray()));
        check("newest first", again.notes().get(0).text.equals(second.text)
                && again.notes().get(1).text.equals(first.text));
        String id = again.notes().get(0).photos.get(0);
        check("photo", Arrays.equals(photo, again.photo(id))
                && Arrays.equals("miniatura".getBytes(), again.thumbnail(id)));

        for (File file : directory.listFiles()) {
            String content = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            check("nothing readable in " + file.getName(), !content.contains("Spotkanie")
                    && !content.contains("xxxx") && !content.contains("zdjecie")
                    && !content.contains("miniatura"));
            check("no date", file.lastModified() == 0);
        }
        Note tiny = new Note(NoteStore.newId());
        tiny.text = "a";
        again.save(tiny);
        check("short notes have one size", size(directory, first) == size(directory, tiny));

        File a = new File(directory, "note-" + first.id);
        File b = new File(directory, "note-" + tiny.id);
        byte[] swapped = Files.readAllBytes(a.toPath());
        Files.write(b.toPath(), swapped);
        File orphan = new File(directory, "photo-" + NoteStore.newId());
        Files.write(orphan.toPath(), new byte[10]);
        check("a swapped file is not shown", again.notes().size() == 2);
        check("and nothing is cleaned up then", orphan.exists());
        again.delete(tiny);
        again.notes();
        check("left over photos are deleted", !orphan.exists());

        again.setPassword("inne hasło 22".toCharArray());
        NoteStore third = new NoteStore(directory, PLAIN);
        check("old password", !third.unlock("dobre hasło".toCharArray()));
        check("new password", third.unlock("inne hasło 22".toCharArray()));
        check("notes still there", third.notes().size() == 2);

        Note withPhoto = third.notes().get(0);
        third.removePhoto(withPhoto, id);
        check("photo removed", third.notes().get(0).photos.isEmpty() && names(directory, "photo") == 0
                && names(directory, "thumbnail") == 0);

        for (int i = 0; i < 5; i++) {
            long result = Attempts.check(third, "zgaduje 123".toCharArray(), 1000, third::unlock);
            check("attempt " + i, i < 4 ? result == Attempts.WRONG : result > 0);
        }
        check("the right password has to wait too", Attempts.check(
                third, "inne hasło 22".toCharArray(), 1000, third::unlock) > 0);
        third.erase();
        check("everything erased", directory.list().length == 0 && !third.hasPassword());
        directory.delete();
        System.out.println(checks + " checks passed");
    }

    private static long size(File directory, Note note) {
        return new File(directory, "note-" + note.id).length();
    }

    private static int names(File directory, String prefix) throws IOException {
        int count = 0;
        for (String name : directory.list()) {
            count += name.startsWith(prefix) ? 1 : 0;
        }
        return count;
    }

    private static void check(String what, boolean good) {
        if (!good) {
            throw new AssertionError(what);
        }
        checks++;
    }
}

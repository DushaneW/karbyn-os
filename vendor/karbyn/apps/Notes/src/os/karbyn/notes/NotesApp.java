package os.karbyn.notes;

import os.karbyn.lock.Lock;
import os.karbyn.lock.LockedApp;

public final class NotesApp extends LockedApp {
    @Override
    public Lock lock() {
        return Notes.get(this);
    }
}

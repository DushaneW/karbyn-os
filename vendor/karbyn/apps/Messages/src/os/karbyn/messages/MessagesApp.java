package os.karbyn.messages;

import os.karbyn.lock.Lock;
import os.karbyn.lock.LockedApp;

public final class MessagesApp extends LockedApp {
    @Override
    public Lock lock() {
        return Repository.get(this);
    }
}

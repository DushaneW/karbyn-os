package os.karbyn.lock;

import java.util.function.Consumer;

/** The data of an app that can be locked. All results are delivered on the main thread. */
public interface Lock {
    final class State {
        public final boolean hasPassword;
        public final boolean locked;

        /** Locked without a password means that one has to be set first. */
        public State(boolean hasPassword, boolean locked) {
            this.hasPassword = hasPassword;
            this.locked = locked;
        }
    }

    void state(Consumer<State> result);

    /** Delivers Attempts.RIGHT, Attempts.WRONG, or the milliseconds until the next attempt. */
    void unlock(char[] password, Consumer<Long> result);

    /** Sets the first password or, when unlocked, replaces it. */
    void setPassword(char[] password, Runnable done);

    /** Deletes everything that the password protects, and the password. */
    void erase(Runnable done);

    /** Ends the process: nothing else removes every decrypted text from memory. */
    void close();

    void cancelClose();

    /** Says what a password protects. */
    int passwordHint();

    /** Asks before erase(). */
    int eraseQuestion();
}

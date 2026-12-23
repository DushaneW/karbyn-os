package os.karbyn.sms;

/** One row of the list: everything exchanged with a number. */
final class Conversation {
    final long thread;
    final String number;
    /** Null for strangers. */
    String name;
    String newest;
    long time;
    int unread;

    Conversation(long thread, String number) {
        this.thread = thread;
        this.number = number;
    }

    String title() {
        return name == null ? number : name;
    }
}

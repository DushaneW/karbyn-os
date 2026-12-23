package os.karbyn.messages;

final class Message {
    // Stored in the database, so the values must not change.
    static final int RECEIVED = 0;
    static final int UNREADABLE = 1;
    static final int SENDING = 2;
    static final int SENT = 3;
    static final int FAILED = 4;
    static final int CALL_SENT = 5;
    static final int CALL_RECEIVED = 6;

    final long id;
    final long time;
    final int state;
    final String text;

    Message(long id, long time, int state, String text) {
        this.id = id;
        this.time = time;
        this.state = state;
        this.text = text;
    }

    boolean outgoing() {
        return state >= SENDING && state <= CALL_SENT;
    }
}

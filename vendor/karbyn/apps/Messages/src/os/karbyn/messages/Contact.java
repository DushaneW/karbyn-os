package os.karbyn.messages;

/** A paired person. */
final class Contact {
    final long id;
    final String peer;
    final String name;
    final String number;
    /** False until the inviting side's confirmation SMS has arrived. */
    final boolean confirmed;
    final int unread;

    Contact(long id, String peer, String name, String number, boolean confirmed, int unread) {
        this.id = id;
        this.peer = peer;
        this.name = name;
        this.number = number;
        this.confirmed = confirmed;
        this.unread = unread;
    }
}

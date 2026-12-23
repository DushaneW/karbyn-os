package os.karbyn.sms;

/** One SMS of a conversation. */
final class Sms {
    final long id;
    final String text;
    final long time;
    /** One of the MESSAGE_TYPE constants of Telephony.Sms. */
    final int type;

    Sms(long id, String text, long time, int type) {
        this.id = id;
        this.text = text;
        this.time = time;
        this.type = type;
    }
}

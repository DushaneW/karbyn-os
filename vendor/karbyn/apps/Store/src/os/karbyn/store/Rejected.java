package os.karbyn.store;

/** Trying again would not help. */
final class Rejected extends Exception {
    final int reason;

    Rejected(int reason, String details) {
        super(details);
        this.reason = reason;
    }
}

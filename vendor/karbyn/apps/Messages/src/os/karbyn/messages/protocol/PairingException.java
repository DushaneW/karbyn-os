package os.karbyn.messages.protocol;

/** A scanned code that cannot be used for pairing. */
public final class PairingException extends Exception {
    private static final long serialVersionUID = 1;

    PairingException(String message) {
        super(message);
    }

    PairingException(String message, Throwable cause) {
        super(message, cause);
    }
}

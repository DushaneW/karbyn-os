package os.karbyn.vault.crypto;

import java.io.IOException;

/** A vault file that cannot be opened. */
public final class VaultException extends IOException {
    private static final long serialVersionUID = 1;

    public enum Reason {
        NOT_A_VAULT,
        UNSUPPORTED,
        /** GCM cannot tell a wrong password from a damaged start of the file. */
        WRONG_PASSWORD,
        DAMAGED,
    }

    public final Reason reason;

    VaultException(Reason reason) {
        super(reason.name());
        this.reason = reason;
    }
}

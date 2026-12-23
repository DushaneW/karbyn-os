package os.karbyn.share.clean;

import java.io.IOException;

/** The file does not follow its format, so nobody can say what is hidden in it. */
public final class DamagedFileException extends IOException {
    DamagedFileException(String reason) {
        super(reason);
    }
}

package os.karbyn.calls.core;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Address of a relay server, written as host:port/code. The code keeps strangers off the server. */
public final class Relay {
    private static final Pattern FORMAT = Pattern.compile(
            "([A-Za-z0-9.-]{1,60}|\\[[0-9A-Fa-f:.]{2,45}])(?::([0-9]{1,5}))?/([A-Za-z0-9_-]{8,22})");
    private static final int DEFAULT_PORT = 4600;

    public final String host;
    public final int port;
    final String code;

    private Relay(String host, int port, String code) {
        this.host = host;
        this.port = port;
        this.code = code;
    }

    /** Returns null when the text is not a relay address. */
    public static Relay parse(String text) {
        Matcher matcher = FORMAT.matcher(text.trim());
        if (!matcher.matches()) {
            return null;
        }
        int port = matcher.group(2) == null ? DEFAULT_PORT : Integer.parseInt(matcher.group(2));
        return port < 1 || port > 65535 ? null
                : new Relay(matcher.group(1), port, matcher.group(3));
    }

    @Override
    public String toString() {
        return host + (port == DEFAULT_PORT ? "" : ":" + port) + "/" + code;
    }
}

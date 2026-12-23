package os.karbyn.store;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** HTTPS and nothing else, also after a redirect. */
final class Web {
    private static final int TIMEOUT_MILLIS = 30_000;
    private static final int MAX_REDIRECTS = 5;
    private static final int MAX_TEXT = 4 << 20;
    private static final int PARTIAL_CONTENT = 206;

    private Web() {}

    /** Continues at the given byte when the server can, see isPartial(). */
    static HttpURLConnection open(String address, String method, long from) throws IOException {
        URL url = new URL(address);
        for (int i = 0; i < MAX_REDIRECTS; i++) {
            HttpURLConnection connection = connect(url, method, from);
            int status = status(connection);
            if (status == HttpURLConnection.HTTP_OK || status == PARTIAL_CONTENT) {
                return connection;
            }
            String location = connection.getHeaderField("Location");
            connection.disconnect();
            if (status / 100 != 3 || location == null) {
                throw new IOException("status " + status);
            }
            url = new URL(url, location);
        }
        throw new IOException("too many redirects");
    }

    /** Where an address leads to. */
    static String redirect(String address) throws IOException {
        HttpURLConnection connection = connect(new URL(address), "HEAD", 0);
        try {
            status(connection);
            String location = connection.getHeaderField("Location");
            if (location == null) {
                throw new IOException("no redirect");
            }
            return location;
        } finally {
            connection.disconnect();
        }
    }

    private static HttpURLConnection connect(URL url, String method, long from) throws IOException {
        if (!"https".equals(url.getProtocol())) {
            throw new IOException("not https");
        }
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setRequestMethod(method);
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(TIMEOUT_MILLIS);
        connection.setReadTimeout(TIMEOUT_MILLIS);
        // The default name tells the phone's model.
        connection.setRequestProperty("User-Agent", "Karbyn");
        connection.setRequestProperty("Accept-Encoding", "identity");
        if (from > 0) {
            connection.setRequestProperty("Range", "bytes=" + from + "-");
        }
        return connection;
    }

    private static int status(HttpURLConnection connection) throws IOException {
        try {
            return connection.getResponseCode();
        } catch (SecurityException e) {
            throw new IOException("the firewall blocks this app", e);
        }
    }

    static boolean isPartial(HttpURLConnection connection) throws IOException {
        return connection.getResponseCode() == PARTIAL_CONTENT;
    }

    static String text(String address) throws IOException {
        HttpURLConnection connection = open(address, "GET", 0);
        try (InputStream input = connection.getInputStream()) {
            ByteArrayOutputStream text = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int read = input.read(buffer); read >= 0; read = input.read(buffer)) {
                text.write(buffer, 0, read);
                if (text.size() > MAX_TEXT) {
                    throw new IOException("answer too long");
                }
            }
            return new String(text.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            connection.disconnect();
        }
    }
}

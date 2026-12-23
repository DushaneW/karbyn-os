package os.karbyn.store;

import android.net.Uri;
import android.os.Build;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.net.HttpURLConnection;

import os.karbyn.store.core.Version;

/**
 * Where a developer publishes. None of these answers has to be trusted: an APK is only installed
 * when it is signed with the key in the catalog.
 */
interface Source {
    Release latest() throws IOException, JSONException;

    /**
     * The newest release on GitHub. In the file's name VERSION and CODE stand for the numbers in the
     * tag and ARCH for the processor. GitHub's API would list the files, but it answers only 60
     * times an hour for everybody behind the same address.
     */
    static Source gitHub(String repository, String file) {
        return () -> {
            String page = Web.redirect("https://github.com/" + repository + "/releases/latest");
            String path = page.substring(page.lastIndexOf('/') + 1);
            String tag = Uri.decode(path);
            String version = Version.fromTag(tag);
            return new Release("https://github.com/" + repository + "/releases/download/" + path + "/"
                    + file.replace("VERSION", version).replace("CODE", Version.codeFromTag(tag))
                            .replace("ARCH", Build.SUPPORTED_ABIS[0]), tag, version);
        };
    }

    static Source signal() {
        return () -> {
            JSONObject release = new JSONObject(Web.text("https://updates.signal.org/android/latest.json"));
            String version = release.getString("versionName");
            return new Release(release.getString("url"), version, version);
        };
    }

    static Source tor() {
        return () -> {
            String arch = "x86_64".equals(Build.SUPPORTED_ABIS[0]) ? "x86_64" : "aarch64";
            JSONObject release = new JSONObject(Web.text("https://aus1.torproject.org/torbrowser/"
                    + "update_3/release/download-android-" + arch + ".json"));
            String version = release.getString("version");
            return new Release(release.getString("binary"), version, version);
        };
    }

    /** Always the same address. Only the server's mark for the file shows that it is a new one. */
    static Source file(String address) {
        return () -> {
            HttpURLConnection answer = Web.open(address, "HEAD", 0);
            try {
                String mark = answer.getHeaderField("ETag");
                return new Release(address,
                        mark != null ? mark : answer.getHeaderField("Last-Modified") + "", null);
            } finally {
                answer.disconnect();
            }
        };
    }
}

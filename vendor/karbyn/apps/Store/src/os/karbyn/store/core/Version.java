package os.karbyn.store.core;

/** Compares what is installed with what a developer has published. */
public final class Version {
    private Version() {}

    /** The number in a release tag: "v0.30.0" is 0.30.0 and "7.12.14(19532)" is 7.12.14. */
    public static String fromTag(String tag) {
        String version = tag.startsWith("v") ? tag.substring(1) : tag;
        int end = 0;
        while (end < version.length() && isPart(version.charAt(end))) {
            end++;
        }
        return version.substring(0, end);
    }

    /** The number in brackets: "7.12.14(19532)" has the code 19532. Empty when there is none. */
    public static String codeFromTag(String tag) {
        int start = tag.indexOf('(');
        int end = tag.indexOf(')', start);
        return start < 0 || end < 0 ? "" : tag.substring(start + 1, end);
    }

    /** An app may say more than its release does: "16.0.4 (153.9.0esr)" is release 16.0.4. */
    public static boolean isSame(String installed, String release) {
        return installed != null && !release.isEmpty() && installed.startsWith(release)
                && (installed.length() == release.length() || !isPart(installed.charAt(release.length())));
    }

    private static boolean isPart(char c) {
        return c >= '0' && c <= '9' || c == '.';
    }
}

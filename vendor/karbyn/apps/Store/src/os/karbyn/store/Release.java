package os.karbyn.store;

/** The newest file that a developer offers for this phone. */
final class Release {
    final String url;
    /** Changes with every release. */
    final String id;
    /** Null when the source does not tell. */
    final String version;

    Release(String url, String id, String version) {
        this.url = url;
        this.id = id;
        this.version = version;
    }
}

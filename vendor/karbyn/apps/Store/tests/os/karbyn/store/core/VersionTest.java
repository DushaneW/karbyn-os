package os.karbyn.store.core;

/** Runs without Android: app_dev.py test store. */
public final class VersionTest {
    private static int checks;

    public static void main(String[] arguments) {
        check(Version.fromTag("v0.30.0").equals("0.30.0"));
        check(Version.fromTag("7.12.14(19532)").equals("7.12.14"));
        check(Version.fromTag("1.33.12").equals("1.33.12"));
        check(Version.fromTag("nightly").isEmpty());
        check(Version.codeFromTag("7.12.14(19532)").equals("19532"));
        check(Version.codeFromTag("v0.30.0").isEmpty());
        check(Version.codeFromTag("1.0(").isEmpty());
        check(Version.isSame("8.39.5", "8.39.5"));
        check(Version.isSame("16.0.4 (153.9.0esr)", "16.0.4"));
        check(!Version.isSame("16.0.4 (153.9.0esr)", "16.0"));
        check(!Version.isSame("8.39.50", "8.39.5"));
        check(!Version.isSame("8.39", "8.39.5"));
        check(!Version.isSame("8.39.5", ""));
        check(!Version.isSame(null, "8.39.5"));
        System.out.println(checks + " checks passed");
    }

    private static void check(boolean passed) {
        checks++;
        if (!passed) {
            throw new AssertionError("check " + checks + " failed");
        }
    }
}

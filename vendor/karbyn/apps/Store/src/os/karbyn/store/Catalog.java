package os.karbyn.store;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The apps on offer. The keys were taken from the developers' files and compared with the
 * fingerprints published by the developers or by the AppVerifier project.
 */
final class Catalog {
    static final class Entry {
        final String app;
        final String name;
        final int section;
        final int description;
        /** Installed on the first day without asking. */
        final boolean first;
        final Source source;
        /** SHA-256 of the certificates that an update may be signed with. */
        final List<String> signers;

        private Entry(String app, String name, int section, int description, boolean first,
                Source source, String... signers) {
            this.app = app;
            this.name = name;
            this.section = section;
            this.description = description;
            this.first = first;
            this.source = source;
            this.signers = Collections.unmodifiableList(Arrays.asList(signers));
        }
    }

    static final List<Entry> ENTRIES = Collections.unmodifiableList(Arrays.asList(
            new Entry("org.thoughtcrime.securesms", "Signal",
                    R.string.messengers, R.string.about_signal, true, Source.signal(),
                    // Signal has changed its key. The first one signs for Android 12 and older.
                    "29f34e5f27f211b424bc5bf9d67162c0eafba2da35af35c16416fc446276ba26",
                    "4be4f6cd5be844083e900279dc822af65a547fecc26aba7ff1f5203a45518cd8"),
            new Entry("network.loki.messenger", "Session",
                    R.string.messengers, R.string.about_session, true,
                    Source.gitHub("session-foundation/session-android", "session-VERSION-ARCH-play-release.apk"),
                    "f2a0ecf70686447d1d6c6cbbf58c42890500ccf41af372ae2099303980824edd"),
            new Entry("org.telegram.messenger.web", "Telegram",
                    R.string.messengers, R.string.about_telegram, true,
                    Source.file("https://telegram.org/dl/android/apk"),
                    "49c1522548ebacd46ce322b6fd47f6092bb745d0f88082145caf35e14dcc38e1"),
            new Entry("ch.protonmail.android", "Proton Mail",
                    R.string.mail_web, R.string.about_proton, true,
                    Source.gitHub("ProtonMail/android-mail", "ProtonMail-VERSION_CODE.apk"),
                    "dcc9439ec1a6c6a8d0203f3423ee42bcc8b970628e53cb73a0393f398dd5b853"),
            new Entry("org.torproject.torbrowser", "Tor Browser",
                    R.string.mail_web, R.string.about_tor, true, Source.tor(),
                    "20061f045e737c67375c17794cfedb436a03cec6bacb7cb9f96642205ca2cec8"),
            new Entry("org.fdroid.fdroid", "F-Droid",
                    R.string.more_apps, R.string.about_fdroid, false,
                    Source.file("https://f-droid.org/F-Droid.apk"),
                    "43238d512c1e5eb2d6569f4a3afbf5523418b82e0a3ed1552770abb9a9c9ccab"),
            new Entry("app.accrescent.client", "Accrescent",
                    R.string.more_apps, R.string.about_accrescent, false,
                    Source.gitHub("accrescent/accrescent", "accrescent-VERSION.apk"),
                    "067a40c4193aad51ac87f9ddfdebb15e24a1850babfa4821c28c5c25c3fdc071")));

    private Catalog() {}

    static Entry find(String app) {
        for (Entry entry : ENTRIES) {
            if (entry.app.equals(app)) {
                return entry;
            }
        }
        return null;
    }
}

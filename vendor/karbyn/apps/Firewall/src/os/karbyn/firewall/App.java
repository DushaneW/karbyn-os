package os.karbyn.firewall;

import os.karbyn.icons.IconTile;

/** One row of the list, for one user ID. */
final class App {
    final int uid;
    String label;
    IconTile.Look icon;
    /** Part of the system and without an icon on the home screen. */
    boolean component = true;
    boolean allowed;
    /** When timed access ends, or 0. */
    long end;
    long sent;

    App(int uid) {
        this.uid = uid;
    }
}

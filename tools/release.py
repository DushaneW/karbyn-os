#!/usr/bin/env python3
"""Build the apps that also work on other Android phones, for a release on GitHub.

Usage:
    release.py

Writes the APKs and their checksums to build/release. Needs what app_dev.py needs. They are signed
with the key in build/debug.keystore. An update has to be signed with the same key, so keep a copy
of this file in a safe place and never publish it.
"""

import hashlib
import shutil
import sys

import app_dev

RELEASE = app_dev.BUILD / "release"
APPS = {
    "Karbyn-SMS": (app_dev.MESSAGES, "messages"),
    "Karbyn-Call": (app_dev.CALLS, "calls"),
    "Karbyn-Notes": (app_dev.NOTES, "notes"),
    "Karbyn-Vault": (app_dev.VAULT, "vault"),
    "Karbyn-SafeShare": (app_dev.SAFE_SHARE, "safeshare"),
    "Karbyn-Home": (app_dev.HOME, "home"),
}


def main():
    if len(sys.argv) != 1:
        sys.exit(__doc__)
    app_dev.clean(RELEASE)
    lines = []
    for name, (app, directory) in APPS.items():
        apk = app_dev.apk(app, app_dev.BUILD / directory, ("arm64-v8a", "x86_64"))
        target = RELEASE / f"{name}-{app_dev.VERSION}.apk"
        shutil.copyfile(apk, target)
        lines.append(f"{hashlib.sha256(target.read_bytes()).hexdigest()}  {target.name}\n")
    (RELEASE / "SHA256SUMS.txt").write_text("".join(lines), newline="\n")
    print("".join(lines), end="")


if __name__ == "__main__":
    main()

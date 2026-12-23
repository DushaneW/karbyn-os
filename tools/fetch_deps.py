#!/usr/bin/env python3
"""Download the libraries of the Messages app into build/deps and verify them.

Usage:
    fetch_deps.py
"""

import hashlib
import sys
import time
import urllib.request
from pathlib import Path

DEPS = Path(__file__).resolve().parent.parent / "build/deps"
SIGNAL = "https://build-artifacts.signal.org/libraries/maven/org/signal"
CENTRAL = "https://repo1.maven.org/maven2"
# Central refuses addresses that many people share. The checksums make any copy as good.
MIRROR = "https://maven-central.storage-download.googleapis.com/maven2"
ATTEMPTS = 6

FILES = {
    f"{SIGNAL}/libsignal-client/0.110.0/libsignal-client-0.110.0.jar":
        "00dfa25701212d82dae1e9f42341a856190d9316e36433124dcacedfe28854e8",
    f"{SIGNAL}/libsignal-android/0.110.0/libsignal-android-0.110.0.aar":
        "e1befd95c7f77a991d0b39238348d12f16b74530bafb376d6add9b4070c5e73d",
    f"{CENTRAL}/org/jetbrains/kotlin/kotlin-stdlib/2.2.20/kotlin-stdlib-2.2.20.jar":
        "8836ccffd3585fadda9901244b20d42901d2f3cd581058d8434e2ffabcf3a3e7",
    f"{CENTRAL}/com/google/zxing/core/3.6.0/core-3.6.0.jar":
        "79f35eddfe9d72b3a0c84324a712d6fd4c14263e34cff15cb2ab1f3fad6e5392",
}


def digest(path):
    with path.open("rb") as file:
        return hashlib.file_digest(file, "sha256").hexdigest()


def download(url, target):
    for attempt in range(ATTEMPTS):
        source = url.replace(CENTRAL, MIRROR) if attempt % 2 else url
        request = urllib.request.Request(source, headers={"User-Agent": "Karbyn"})
        try:
            with urllib.request.urlopen(request, timeout=60) as response, target.open("wb") as out:
                while block := response.read(1 << 20):
                    out.write(block)
            return
        except OSError as error:
            if attempt == ATTEMPTS - 1:
                sys.exit(f"{url}: {error}")
            print(f"{error}, trying again", flush=True)
            time.sleep(2 ** attempt)


def fetch(url, expected):
    path = DEPS / url.rsplit("/", 1)[1]
    if not path.exists():
        partial = path.with_suffix(".part")
        download(url, partial)
        partial.replace(path)
    actual = digest(path)
    if actual != expected:
        path.unlink()
        sys.exit(f"{path.name}: checksum is {actual}, expected {expected}")
    print(f"{path.name}: ok")


def main():
    if len(sys.argv) != 1:
        sys.exit(__doc__)
    DEPS.mkdir(parents=True, exist_ok=True)
    for url, expected in FILES.items():
        fetch(url, expected)


if __name__ == "__main__":
    main()

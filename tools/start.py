#!/usr/bin/env python3
"""Open the Karbyn apps on two emulated phones. Gets everything that is missing first.

Usage:
    start.py
    start.py prepare

Java and the Android tools are looked for on this computer and otherwise downloaded into
build/tools, where they take 4 GB. Their license has to be accepted once. "prepare" stops before the
phones are made. Everything can be removed by deleting the directory.
"""

import hashlib
import json
import os
import platform
import re
import shutil
import subprocess
import sys
import tarfile
import urllib.request
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
BUILD = ROOT / "build"
TOOLS = BUILD / "tools"
WINDOWS = os.name == "nt"
EXE = ".exe" if WINDOWS else ""
SYSTEM = "windows" if WINDOWS else "linux"
JAVA = ("https://api.adoptium.net/v3/assets/latest/21/hotspot"
        f"?architecture=x64&image_type=jdk&os={SYSTEM}&vendor=eclipse")
ANDROID = "https://dl.google.com/android/repository"
MIN_JAVA = 21
FREE_GIB = 25
# Package of the Android tools and a file that shows whether it is there.
PACKAGES = {
    "platform-tools": f"platform-tools/adb{EXE}",
    "emulator": f"emulator/emulator{EXE}",
    "build-tools;36.1.0": "build-tools/36*/lib/d8.jar",
    "platforms;android-36": "platforms/android-36*/android.jar",
    "system-images;android-36;default;x86_64": "system-images/android-36/default/x86_64/system.img",
}


def say(text):
    print(f"\n== {text}", flush=True)


def read(url):
    request = urllib.request.Request(url, headers={"User-Agent": "Karbyn"})
    with urllib.request.urlopen(request, timeout=60) as answer:
        return answer.read()


def download(url, checksum, algorithm):
    """Into build/tools, checked against the checksum from the maker's own list."""
    TOOLS.mkdir(parents=True, exist_ok=True)
    target = TOOLS / url.rsplit("/", 1)[1]
    digest = hashlib.new(algorithm)
    request = urllib.request.Request(url, headers={"User-Agent": "Karbyn"})
    with urllib.request.urlopen(request, timeout=60) as source, target.open("wb") as output:
        size, done = int(source.headers["Content-Length"]), 0
        while block := source.read(1 << 20):
            output.write(block)
            digest.update(block)
            done += len(block)
            print(f"\r{target.name}: {100 * done // size} %", end="", flush=True)
    print()
    if digest.hexdigest() != checksum:
        target.unlink()
        sys.exit(f"{target.name} was damaged on the way, start again")
    return target


def unpack(archive, directory):
    if archive.suffix == ".zip":
        with zipfile.ZipFile(archive) as source:
            for entry in source.infolist():
                path = Path(source.extract(entry, directory))
                if entry.external_attr >> 16 & 0o111 and path.is_file():
                    path.chmod(0o755)
    else:
        with tarfile.open(archive) as source:
            source.extractall(directory, filter="data")
    archive.unlink()


def java_version(home):
    try:
        text = subprocess.run([str(home / f"bin/javac{EXE}"), "-version"], capture_output=True,
                              text=True, check=True)
        return int(re.search(r"\d+", text.stdout + text.stderr)[0])
    except (OSError, subprocess.CalledProcessError, TypeError):
        return 0


def find_java():
    places = [Path(os.environ[name]) for name in ("JAVA_HOME",) if os.environ.get(name)]
    if compiler := shutil.which("javac"):
        places.append(Path(compiler).resolve().parent.parent)
    for pattern in ("Program Files/Eclipse Adoptium/jdk*", "Program Files/Java/jdk*",
                    "Program Files/Android/Android Studio/jbr", "usr/lib/jvm/*"):
        places += Path(Path.cwd().anchor).glob(pattern)
    places += TOOLS.glob("jdk*")
    return next((home for home in places if java_version(home) >= MIN_JAVA), None)


def get_java():
    if home := find_java():
        return home
    say("Downloading Java")
    package = json.loads(read(JAVA))[0]["binary"]["package"]
    unpack(download(package["link"], package["checksum"], "sha256"), TOOLS)
    return find_java() or sys.exit("Java does not start")


def find_android():
    default = Path(os.environ["LOCALAPPDATA"]) / "Android/Sdk" if WINDOWS else Path.home() / "Android/Sdk"
    for place in (os.environ.get("ANDROID_HOME"), default):
        if place and Path(place).is_dir():
            return Path(place)
    return TOOLS / "android"


def missing_packages(sdk):
    return [name for name, file in PACKAGES.items() if not any(sdk.glob(file))]


def sdk_manager(sdk):
    name = "sdkmanager.bat" if WINDOWS else "sdkmanager"
    for place in (*sdk.glob("cmdline-tools/*/bin"), TOOLS / "cmdline-tools/bin"):
        if (place / name).exists():
            return place / name
    say("Downloading the Android tools")
    catalog = read(f"{ANDROID}/repository2-3.xml").decode()
    package = re.search(r'<remotePackage path="cmdline-tools;latest".*?</remotePackage>', catalog, re.S)
    system = "win" if WINDOWS else "linux"
    checksum, file = re.search(r"<checksum[^>]*>([0-9a-f]+)</checksum>\s*"
                               rf"<url>(commandlinetools-{system}-[^<]+)</url>", package[0]).groups()
    unpack(download(f"{ANDROID}/{file}", checksum, "sha1"), TOOLS)
    return TOOLS / "cmdline-tools/bin" / name


def ask_for_license(sdk):
    """The tools from Google do not always ask."""
    if (sdk / "licenses/android-sdk-license").exists():
        return
    say("The Android tools belong to Google and have their own license:")
    print("   https://developer.android.com/studio/terms")
    if input("   Do you accept it? Type yes: ").strip().lower() not in ("y", "yes"):
        sys.exit("Nothing was downloaded from Google.")


def get_android(environment):
    sdk = find_android()
    if missing := missing_packages(sdk):
        ask_for_license(sdk)
        manager = sdk_manager(sdk)
        say("Downloading parts of Android")
        sdk.mkdir(parents=True, exist_ok=True)
        # In a file, because Windows would split the names at the semicolons.
        names = TOOLS / "packages.txt"
        TOOLS.mkdir(parents=True, exist_ok=True)
        names.write_text("\n".join(missing) + "\n")
        subprocess.run([str(manager), f"--sdk_root={sdk}", f"--package_file={names}"],
                       env=environment, check=True)
        if still := missing_packages(sdk):
            sys.exit("not installed: " + ", ".join(still))
    return sdk


def is_outdated():
    """Also true when nothing has been built yet."""
    apks = [apk for apk in BUILD.glob("*/apk/Karbyn*.apk") if apk.parent.parent.name != "preview"]
    apps = [path for path in (ROOT / "vendor/karbyn/apps").iterdir() if path.is_dir()]
    if len(apks) < len(apps):
        return True
    sources = [path.stat().st_mtime for path in (ROOT / "vendor/karbyn").rglob("*") if path.is_file()]
    return max(sources) > min(apk.stat().st_mtime for apk in apks)


def main(arguments):
    if arguments not in ([], ["prepare"]):
        sys.exit(__doc__)
    if platform.machine().lower() not in ("amd64", "x86_64") or sys.platform == "darwin":
        sys.exit("The emulated phones need a computer with an Intel or AMD processor and Windows "
                 "or Linux.")
    phones = all((BUILD / f"preview/{name}.avd").is_dir() for name in ("ala", "ola"))
    if not phones and shutil.disk_usage(ROOT).free < FREE_GIB << 30:
        sys.exit(f"{FREE_GIB} GB of free disk space are needed.")

    environment = dict(os.environ)
    environment["JAVA_HOME"] = str(get_java())
    environment["ANDROID_HOME"] = str(get_android(environment))

    def step(title, *command):
        say(title)
        subprocess.run([sys.executable, str(ROOT / "tools" / command[0]), *command[1:]],
                       env=environment, check=True)

    pillow = TOOLS / "python"
    if not (pillow / "PIL").is_dir():
        say("Downloading a library for pictures")
        subprocess.run([sys.executable, "-m", "pip", "install", "--quiet", "--upgrade", "--target",
                        str(pillow), "pillow>=11,<13"], check=True)
    environment["PYTHONPATH"] = str(pillow)
    if outdated := is_outdated():
        step("Downloading the libraries", "fetch_deps.py")
        step("Building the apps", "app_dev.py", "apk", "all")
    if arguments:
        return
    if not phones:
        step("Making two phones. This is needed once and takes a while", "preview.py", "setup")
    elif outdated:
        step("Updating the phones", "preview.py", "update")
    step("Opening the phones. Keep this window open", "preview.py")


if __name__ == "__main__":
    try:
        main(sys.argv[1:])
    except subprocess.CalledProcessError as error:
        sys.exit(f"stopped: exit code {error.returncode}")
    except KeyboardInterrupt:
        pass

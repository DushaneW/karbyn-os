#!/usr/bin/env python3
"""Build and test the Karbyn apps without the Android source tree.

Usage:
    app_dev.py test APP [RELAY]
    app_dev.py apk APP
    app_dev.py apk all
    app_dev.py prebuilt messages

APP is vault, messages, calls, notes, safeshare, store, sms, phone, firewall, home, shield or setup;
the last six have no tests. With the address of a running server/relay.py as RELAY, the tests of the
calls app also call through it. Needs JAVA_HOME and ANDROID_HOME with platform 36 and build-tools; a
platform unpacked to build/sdk/platforms works too. The messages app also needs fetch_deps.py.

"apk" builds for an x86_64 emulator. "prebuilt" also includes arm64 and replaces the APK that the
OS build picks up. Both are signed with a throwaway key; the OS build signs its copy again.
"""

import os
import re
import shutil
import struct
import subprocess
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
BUILD = ROOT / "build"
DEPS = BUILD / "deps"
APPS = ROOT / "vendor/karbyn/apps"
SHARED_RESOURCES = ROOT / "vendor/karbyn/ui/res"
SHARED_SOURCES = ROOT / "vendor/karbyn/common/src"
MODULES = ROOT / "vendor/karbyn"
TARGET_SDK = "36"
VERSION = (ROOT / "VERSION").read_text().strip()

LIBSIGNAL = DEPS / "libsignal-client-0.110.0.jar"
LIBSIGNAL_ANDROID = DEPS / "libsignal-android-0.110.0.aar"
KOTLIN = DEPS / "kotlin-stdlib-2.2.20.jar"
ZXING = DEPS / "core-3.6.0.jar"
NATIVE = "libsignal_jni.so"


class App:
    def __init__(self, source, name, min_sdk, test, tested, libraries=(), native=False,
                 modules=()):
        self.source = source
        self.name = name
        self.min_sdk = min_sdk
        self.test = test
        self.tested = tested
        self.libraries = libraries
        self.native = native
        self.modules = [MODULES / module for module in modules]


VAULT = App(APPS / "Vault", "KarbynVault", "26", "os.karbyn.vault.crypto.VaultFileTest",
            "src/os/karbyn/vault/crypto")
CALLS = App(APPS / "Calls", "KarbynCalls", "33", "os.karbyn.calls.core.CallTest",
            "src/os/karbyn/calls/core", modules=["icons", "people"])
FIREWALL = App(APPS / "Firewall", "KarbynFirewall", "33", None, None, modules=["icons"])
NOTES = App(APPS / "Notes", "KarbynNotes", "33", "os.karbyn.notes.store.NoteStoreTest",
            "src/os/karbyn/notes/store", modules=["lock"])
SAFE_SHARE = App(APPS / "SafeShare", "KarbynSafeShare", "33", "os.karbyn.share.clean.CleanTest",
                 "src/os/karbyn/share/clean", modules=["icons"])
PHONE = App(APPS / "Phone", "KarbynPhone", "33", None, None, modules=["icons", "people"])
SMS = App(APPS / "Sms", "KarbynSms", "33", None, None, modules=["icons", "people"])
HOME = App(APPS / "Home", "KarbynHome", "33", None, None, modules=["icons"])
SETUP = App(APPS / "Setup", "KarbynSetup", "33", None, None)
SHIELD = App(APPS / "Shield", "KarbynShield", "33", None, None)
STORE = App(APPS / "Store", "KarbynStore", "34", "os.karbyn.store.core.VersionTest",
            "src/os/karbyn/store/core", modules=["icons", "people"])
MESSAGES = App(APPS / "Messages", "KarbynMessages", "33",
               "os.karbyn.messages.protocol.MessengerTest", "src/os/karbyn/messages/protocol",
               (LIBSIGNAL, KOTLIN, ZXING), native=True, modules=["lock"])


def version_code():
    major, minor, patch = map(int, VERSION.split("."))
    return str(major * 10000 + minor * 100 + patch)


def run(*command):
    subprocess.run([str(part) for part in command], check=True)


def tool(directory, name):
    path = shutil.which(name, path=str(directory))
    if not path:
        sys.exit(f"{name} not found in {directory}")
    return path


def java(name):
    if "JAVA_HOME" not in os.environ:
        sys.exit("JAVA_HOME is not set")
    return tool(Path(os.environ["JAVA_HOME"]) / "bin", name)


def newest(*directories):
    def version(path):
        return [int(number) for number in re.findall(r"\d+", path.name)]
    found = [path for directory in directories for path in directory.glob("*") if version(path)]
    if not found:
        sys.exit(f"nothing installed in {directories[0]}")
    return max(found, key=version)


def clean(path):
    shutil.rmtree(path, ignore_errors=True)
    path.mkdir(parents=True)
    return path


def classpath(*entries):
    return os.pathsep.join(map(str, entries))


def compile_java(output, sources, *options):
    files = [path for source in sources for path in sorted(source.rglob("*.java"))]
    run(java("javac"), "-encoding", "UTF-8", "-proc:none", "-d", output, *options, *files)


def strip(elf):
    """Drop everything the loader does not need, which is over 90 % of the libsignal builds.

    Handles 64-bit little-endian files whose loaded sections come first, as linkers write them.
    """
    header = struct.Struct("<16sHHIQQQIHHHHHH")
    section = struct.Struct("<IIQQQQIIQQ")
    fields = list(header.unpack_from(elf))
    offset, count, names = fields[6], fields[12], fields[13]
    sections = [list(section.unpack_from(elf, offset + i * section.size)) for i in range(count)]
    loaded, no_bits = 0x2, 8
    kept = [i for i, entry in enumerate(sections) if i == 0 or entry[2] & loaded]
    end = max(sections[i][4] + (0 if sections[i][1] == no_bits else sections[i][5]) for i in kept)
    if any(entry[4] < end for i, entry in enumerate(sections) if i not in kept and entry[5]):
        raise ValueError("unexpected section order")

    data = bytearray(elf[:end])
    index = {old: new for new, old in enumerate(kept)}
    names_size = sections[names][5]
    names_offset = len(data)
    data += elf[sections[names][4]:sections[names][4] + names_size]
    data += bytes(-len(data) % 8)
    fields[6], fields[12], fields[13] = len(data), len(kept) + 1, len(kept)
    for i in kept:
        sections[i][6] = index.get(sections[i][6], 0)
        data += section.pack(*sections[i])
    names_entry = sections[names]
    names_entry[4] = names_offset
    data += section.pack(*names_entry)
    header.pack_into(data, 0, *fields)
    return bytes(data)


def test(app, work, *arguments):
    if app.test is None:
        sys.exit(f"{app.name} has no tests")
    classes = clean(work / "test-classes")
    compile_java(classes, [SHARED_SOURCES, app.source / app.tested, app.source / "tests"],
                 "--release", "11", "-cp", classpath(classes, *app.libraries))
    run(java("java"), "--enable-native-access=ALL-UNNAMED", "-cp",
        classpath(classes, *app.libraries), app.test, *arguments)


def apk(app, work, architectures=("x86_64",)):
    if "ANDROID_HOME" not in os.environ:
        sys.exit("ANDROID_HOME is not set")
    sdk = Path(os.environ["ANDROID_HOME"])
    android_jar = newest(sdk / "platforms", BUILD / "sdk/platforms") / "android.jar"
    build_tools = newest(sdk / "build-tools")
    aapt2 = tool(build_tools, "aapt2")

    out = clean(work / "apk")
    generated, classes, dex = out / "gen", out / "classes", out / "dex"
    unsigned, aligned = out / "unsigned.apk", out / f"{app.name}.apk"
    classes.mkdir()
    dex.mkdir()
    compiled = []
    for resources in (SHARED_RESOURCES, *(path / "res" for path in app.modules), app.source / "res"):
        compiled.append(out / f"res{len(compiled)}.zip")
        run(aapt2, "compile", "--dir", resources, "-o", compiled[-1])
    run(aapt2, "link", "-I", android_jar, "--manifest", app.source / "AndroidManifest.xml",
        "--java", generated, "--min-sdk-version", app.min_sdk, "--target-sdk-version", TARGET_SDK,
        "--version-code", version_code(), "--version-name", VERSION,
        *(part for path in app.modules
          for part in ("--extra-packages", f"os.karbyn.{path.name}")), "-o", unsigned, *compiled)
    # android.jar leaves out the class that javac needs for lambdas.
    boot_classpath = classpath(android_jar, build_tools / "core-lambda-stubs.jar")
    compile_java(classes, [SHARED_SOURCES, *(path / "src" for path in app.modules),
                           app.source / "src", generated], "-source", "8", "-target", "8",
                 "-Xlint:-options", "-bootclasspath", boot_classpath,
                 "-cp", classpath(classes, *app.libraries))
    # An archive instead of the class files, because their paths exceed the Windows command limit.
    jar = Path(shutil.make_archive(str(out / "classes"), "zip", classes))
    run(java("java"), "-cp", build_tools / "lib/d8.jar", "com.android.tools.r8.D8",
        "--lib", android_jar, "--min-api", app.min_sdk, "--output", dex, jar, *app.libraries)
    with zipfile.ZipFile(unsigned, "a", zipfile.ZIP_DEFLATED) as archive:
        for file in sorted(dex.glob("*.dex")):
            archive.write(file, file.name)
        if app.native:
            with zipfile.ZipFile(LIBSIGNAL_ANDROID) as library:
                for architecture in architectures:
                    archive.writestr(f"lib/{architecture}/{NATIVE}",
                                     strip(library.read(f"jni/{architecture}/{NATIVE}")),
                                     zipfile.ZIP_STORED)
    run(tool(build_tools, "zipalign"), "-f", "-P", "16", "4", unsigned, aligned)

    keystore = BUILD / "debug.keystore"
    if not keystore.exists():
        run(java("keytool"), "-genkeypair", "-keystore", keystore, "-storepass", "android",
            "-alias", "debug", "-keyalg", "EC", "-groupname", "secp256r1", "-validity", "10000",
            "-dname", "CN=Karbyn debug")
    run(java("java"), "-jar", build_tools / "lib/apksigner.jar", "sign", "--ks", keystore,
        "--ks-pass", "pass:android", aligned)
    print(aligned.relative_to(ROOT).as_posix())
    return aligned


def prebuilt(app, work):
    if not app.native:
        sys.exit(f"{app.name} is built from source by the OS build")
    target = app.source / "prebuilt" / f"{app.name}.apk"
    target.parent.mkdir(exist_ok=True)
    shutil.copyfile(apk(app, work, ("arm64-v8a", "x86_64")), target)
    print(target.relative_to(ROOT).as_posix())


if __name__ == "__main__":
    commands = {"test": test, "apk": apk, "prebuilt": prebuilt}
    apps = {"vault": VAULT, "messages": MESSAGES, "calls": CALLS,
            "firewall": FIREWALL, "home": HOME, "shield": SHIELD,
            "safeshare": SAFE_SHARE, "notes": NOTES,
            "phone": PHONE, "sms": SMS, "setup": SETUP, "store": STORE}
    with_relay = sys.argv[1:3] == ["test", "calls"] and len(sys.argv) == 4
    every = sys.argv[1:] == ["apk", "all"]
    if not every and ((len(sys.argv) != 3 and not with_relay) or sys.argv[1] not in commands
                      or sys.argv[2] not in apps):
        sys.exit(__doc__)
    try:
        for name in apps if every else [sys.argv[2]]:
            commands[sys.argv[1]](apps[name], BUILD / name, *sys.argv[3:])
    except subprocess.CalledProcessError as error:
        sys.exit(f"{Path(error.cmd[0]).name} failed with exit code {error.returncode}")

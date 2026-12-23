#!/usr/bin/env python3
"""Show the Karbyn apps on emulated phones before there is an OS build.

Usage:
    preview.py setup
    preview.py update
    preview.py [start]
    preview.py stop

"setup" makes two phones, Ala and Ola, from an Android 16 system image. The apps are installed as
parts of the system and internet access works as in GrapheneOS. "update" installs newer builds of
the apps and keeps their data. "start" opens both, pairs them the first time, carries SMS between
them, makes the firewall's changes effective and runs a relay for calls that only this computer can
reach. It ends with the phones.

This is Android with our apps, not Karbyn OS: the hardening of GrapheneOS and the stricter settings
are missing. See docs/development.md for what has to be installed.
"""

import asyncio
import base64
import hashlib
import json
import os
import re
import secrets
import shutil
import socket
import struct
import subprocess
import sys
import time
import urllib.request
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "server"))

import pairing  # noqa: E402
import relay  # noqa: E402

BUILD = ROOT / "build"
PREVIEW = BUILD / "preview"
KEYS = PREVIEW / "keys"
CODE = PREVIEW / "relay-code"
KARBYN = ROOT / "vendor/karbyn"
SDK = Path(os.environ.get("ANDROID_HOME") or Path.home() / (
    "AppData/Local/Android/Sdk" if os.name == "nt" else "Android/Sdk"))
IMAGE = next((path for path in (BUILD / "sdk/image/x86_64",
                                SDK / "system-images/android-36/default/x86_64")
              if path.exists()), None)
EXE = ".exe" if os.name == "nt" else ""
ADB = SDK / f"platform-tools/adb{EXE}"
RELAY_PORT = 4600
AOSP_KEYS = ("https://android.googlesource.com/platform/build/+/refs/tags/android-16.0.0_r1"
             "/target/product/security")
TEST_KEY = {
    "platform.pk8":
        "1ad8ef556870edb70f69a9d3c112544c07de5162ba440d84d33f8bb0c5962875",
    "platform.x509.pem":
        "9837de028f460c35cc8d3fa45f14eecce30f6fbfe4b93d399aef1acb80c20d14",
}

# Name, directory on the phone.
APPS = [
    ("home", "KarbynHome", "/product/priv-app"),
    ("shield", "KarbynShield", "/product/priv-app"),
    ("store", "KarbynStore", "/product/priv-app"),
    ("setup", "KarbynSetup", "/product/app"),
    ("firewall", "KarbynFirewall", "/product/app"),
    ("calls", "KarbynCalls", "/product/app"),
    ("messages", "KarbynMessages", "/product/app"),
    ("notes", "KarbynNotes", "/product/app"),
    ("phone", "KarbynPhone", "/product/priv-app"),
    ("sms", "KarbynSms", "/product/app"),
    ("safeshare", "KarbynSafeShare", "/product/app"),
    ("vault", "KarbynVault", "/product/app"),
]
SYSTEM_SIGNED = ["firewall", "setup"]
# Replaced by our own apps, or test programs that are only part of the emulator.
UNWANTED = ["com.android.calendar", "com.android.contacts", "com.android.dialer",
            "com.android.messaging", "com.android.music", "com.android.quicksearchbox",
            "com.android.stk", "org.chromium.webview_shell"]
ROLES = {"DIALER": "os.karbyn.phone", "HOME": "os.karbyn.home", "SMS": "os.karbyn.sms"}
ACCENT = "C6F135"
SYSTEM_USERS = ["system", "radio", "network_stack", "bluetooth", "nfc", "wifi", "secure_element",
                "dns_tether", "root", "shell"]


class Phone:
    def __init__(self, name, port, x):
        self.name = name
        self.port = port
        self.x = x
        self.directory = PREVIEW / f"{name}.avd"

    def adb(self, *command):
        return subprocess.run([str(ADB), "-s", f"emulator-{self.port}", *map(str, command)],
                              capture_output=True).stdout

    def shell(self, command):
        return self.adb("shell", command).decode("utf-8", "replace").replace("\r", "").strip()

    def is_running(self):
        """Also true while the phone restarts, which is what the kill switch does."""
        try:
            socket.create_connection(("127.0.0.1", self.port), 2).close()
            return True
        except OSError:
            return False

    def make_root(self):
        if self.shell("id -u") == "2000":
            self.adb("root")
            time.sleep(3)

    def hide_developer_notices(self):
        for key in self.shell("cmd notification list").split("\n"):
            if "|android|" in key:
                self.shell(f"cmd notification snooze --for 604800000 '{key.strip()}'")

    def create(self):
        shutil.rmtree(self.directory, ignore_errors=True)
        self.directory.mkdir(parents=True)
        (PREVIEW / f"{self.name}.ini").write_text(
            f"avd.ini.encoding=UTF-8\npath={self.directory.as_posix()}\ntarget=android-36\n")
        (self.directory / "config.ini").write_text("\n".join([
            f"AvdId = {self.name}", f"avd.ini.displayname = Karbyn {self.name.title()}",
            "abi.type = x86_64", "disk.dataPartition.size = 6442450944", "hw.cpu.arch = x86_64",
            "hw.cpu.ncore = 4", "hw.gpu.enabled = yes", "hw.camera.back = virtualscene",
            "hw.camera.front = none", "hw.keyboard = yes", "hw.lcd.density = 420",
            "hw.lcd.height = 2400", "hw.lcd.width = 1080", "hw.ramSize = 2560",
            f"image.sysdir.1 = {IMAGE.as_posix()}/", "tag.id = default", ""]))
        (self.directory / "emulator-user.ini").write_text(f"window.x = {self.x}\nwindow.y = 40\n")

    def launch(self, *options):
        environment = dict(os.environ, ANDROID_AVD_HOME=str(PREVIEW), ANDROID_SDK_ROOT=str(SDK))
        log = open(PREVIEW / f"{self.name}.log", "w")
        subprocess.Popen(
            [str(SDK / f"emulator/emulator{EXE}"), "-avd", self.name, "-port", str(self.port),
             "-sysdir", str(IMAGE), "-writable-system", "-no-snapshot", "-no-metrics",
             "-gpu", "auto", "-timezone", "Europe/Warsaw", *options],
            env=environment, stdout=log, stderr=log)

    def wait(self):
        """Until the system is up and has stayed up for a while."""
        end = time.time() + 400
        while time.time() < end:
            if self.shell("getprop sys.boot_completed") == "1":
                server = self.shell("pidof system_server")
                time.sleep(10)
                if server and self.shell("pidof system_server") == server:
                    self.adb("root")
                    time.sleep(4)
                    return
            time.sleep(3)
        sys.exit(f"{self.name} does not start, see {PREVIEW / self.name}.log")

    def reboot(self):
        before = self.shell("cat /proc/sys/kernel/random/boot_id")
        self.shell("sync; reboot")
        end = time.time() + 120
        while time.time() < end:
            time.sleep(3)
            now = self.shell("cat /proc/sys/kernel/random/boot_id")
            if now and now != before:
                break
        self.wait()

    def make_writable(self):
        for _ in range(5):
            self.adb("remount")
            if self.shell("touch /system/writable && rm /system/writable && echo yes") == "yes":
                return
            time.sleep(3)
        sys.exit(f"{self.name}: the system partition stays read-only")

    def push(self, source, target):
        self.adb("push", source, target)
        if self.shell(f"stat -c %s {target}") != str(Path(source).stat().st_size):
            sys.exit(f"{self.name}: cannot write {target}")
        # Android skips files that look older than what it remembers about them.
        self.shell(f"touch {target}; chmod 644 {target}; restorecon {target}")


PHONES = [Phone("ala", 5580, 60), Phone("ola", 5582, 620)]
NONE = [False, False]


def fetch_keys():
    """AOSP's public test key, which also signs the emulator's system. It protects nothing."""
    KEYS.mkdir(parents=True, exist_ok=True)
    for name, checksum in TEST_KEY.items():
        path = KEYS / name
        if not path.exists():
            with urllib.request.urlopen(f"{AOSP_KEYS}/{name}?format=TEXT", timeout=60) as answer:
                path.write_bytes(base64.b64decode(answer.read()))
        if hashlib.sha256(path.read_bytes()).hexdigest() != checksum:
            path.unlink()
            sys.exit(f"{name} is not the file from AOSP, try again")


def sign(source, target):
    shutil.copyfile(source, target)
    tools = max((SDK / "build-tools").iterdir(), key=lambda path: path.name)
    subprocess.run([str(Path(os.environ["JAVA_HOME"]) / "bin/java"), "-jar",
                    str(tools / "lib/apksigner.jar"), "sign", "--key", str(KEYS / "platform.pk8"),
                    "--cert", str(KEYS / "platform.x509.pem"), str(target)], check=True)


def make_internet_removable(manifest):
    """Turn the INTERNET permission from "normal" into "dangerous" in a binary manifest."""
    data = bytearray(manifest)

    def number(kind, position):
        return struct.unpack_from("<" + kind, data, position)[0]

    strings, position = [], 8
    while position < len(data):
        kind, size = number("H", position), number("I", position + 4)
        if kind == 0x0001:
            count, start = number("I", position + 8), position + number("I", position + 20)
            if number("I", position + 16) & 0x100:
                sys.exit("unexpected string format")
            for i in range(count):
                entry = start + number("I", position + 28 + 4 * i)
                length = number("H", entry)
                strings.append(data[entry + 2:entry + 2 + 2 * length].decode("utf-16le", "replace"))
        elif kind == 0x0102 and strings[number("I", position + 20)] == "permission":
            entries = [position + 36 + 20 * i for i in range(number("H", position + 28))]
            attributes = {strings[number("I", entry + 4)]: entry for entry in entries}
            if strings[number("I", attributes["name"] + 8)] == "android.permission.INTERNET":
                level = attributes["protectionLevel"] + 16
                struct.pack_into("<I", data, level, number("I", level) & ~0xf | 1)
                return bytes(data)
        position += size
    sys.exit("INTERNET permission not found")


def replace_defaults(table):
    """Make our apps the ones that the system itself falls back to, for example for 112."""
    data = bytearray(table)
    for old, new in ((b"com.android.dialer", b"os.karbyn.phone"),
                     (b"com.android.messaging", b"os.karbyn.sms")):
        # Two lengths, the text and a zero. The space left over is never read.
        entry = bytes([len(old), len(old)]) + old + b"\0"
        position = data.find(entry)
        if position < 0:
            sys.exit(f"{old.decode()} not found in the system's resources")
        text = bytes([len(new), len(new)]) + new + b"\0"
        data[position:position + len(text)] = text
    return bytes(data)


def make_framework(phone):
    """The system's resources with a removable internet permission, our defaults and wallpaper."""
    original, changed = PREVIEW / "framework-original.apk", PREVIEW / "framework-changed.apk"
    target = PREVIEW / "framework-res.apk"
    if target.exists():
        return target
    phone.adb("pull", "/system/framework/framework-res.apk", original)
    wallpaper = KARBYN / "overlay/frameworks/base/core/res/res/drawable-nodpi/default_wallpaper.jpg"
    with zipfile.ZipFile(original) as source, zipfile.ZipFile(changed, "w") as output:
        for entry in source.infolist():
            data = source.read(entry)
            if entry.filename == "AndroidManifest.xml":
                data = make_internet_removable(data)
            elif entry.filename == "resources.arsc":
                data = replace_defaults(data)
            elif re.fullmatch(r"res/drawable.*/default_wallpaper\.png", entry.filename):
                data = wallpaper.read_bytes()
            output.writestr(entry, data, entry.compress_type)
    tools = max((SDK / "build-tools").iterdir(), key=lambda path: path.name)
    aligned = PREVIEW / "framework-aligned.apk"
    subprocess.run([str(tools / f"zipalign{EXE}"), "-f", "-p", "4", str(changed), str(aligned)],
                   check=True)
    sign(aligned, target)
    return target


def make_overlays():
    """The emulator's versions of what vendor/karbyn/overlay changes in an OS build."""
    aapt2 = max((SDK / "build-tools").iterdir(), key=lambda path: path.name) / f"aapt2{EXE}"
    android = [*BUILD.glob("sdk/platforms/*/android.jar"), *SDK.glob("platforms/*/android.jar")][0]
    for source in sorted((ROOT / "tools/preview-overlays").iterdir()):
        parts, linked = PREVIEW / "overlay.zip", PREVIEW / "overlay.apk"
        target = PREVIEW / f"KarbynPreview{source.name.title()}.apk"
        subprocess.run([str(aapt2), "compile", "--dir", str(source / "res"), "-o", str(parts)],
                       check=True)
        subprocess.run([str(aapt2), "link", "-I", str(android), "--manifest",
                        str(source / "AndroidManifest.xml"), "--min-sdk-version", "33",
                        "--target-sdk-version", "36", "-o", str(linked), str(parts)], check=True)
        sign(linked, target)
        yield source.name, target


def write_text(name, text):
    path = PREVIEW / name
    path.write_text(text, encoding="utf-8", newline="\n")
    return path


def setup(phone):
    print(f"{phone.name}: first start", flush=True)
    phone.create()
    phone.launch("-no-window", "-no-audio")
    phone.wait()
    phone.adb("remount")
    phone.reboot()
    phone.make_writable()

    print(f"{phone.name}: installing", flush=True)
    # In GrapheneOS the system's own parts keep their internet access.
    phone.push(write_text("preview-permissions.xml", "<permissions>\n" + "".join(
        f'    <assign-permission name="android.permission.INTERNET" uid="{user}" />\n'
        for user in SYSTEM_USERS) + "</permissions>\n"), "/system/etc/permissions/karbyn-preview.xml")
    install(phone)
    phone.shell("mkdir -p /product/media")
    phone.push(KARBYN / "branding/bootanimation/1080.zip", "/product/media/bootanimation.zip")

    # Without its records the system hands out the default permissions again.
    phone.shell("setprop persist.sys.locale pl-PL; stop; sleep 2; find /data/misc /data/misc_de "
                "-name 'access.abx*' -o -name 'runtime-permissions*' | xargs rm -f;"
                "rm -rf /data/system/package_cache/*")
    phone.reboot()
    phone.shell("for p in $(pm list packages | cut -d: -f2); do "
                "pm grant $p android.permission.INTERNET 2>/dev/null; done")
    configure(phone)
    # The first look at the home screen came before the old apps were gone.
    phone.shell("am force-stop os.karbyn.home; rm -f /data/data/os.karbyn.home/shared_prefs/look.xml")
    phone.reboot()
    print(f"{phone.name}: ready", flush=True)


def install(phone):
    phone.push(make_framework(phone), "/system/framework/framework-res.apk")
    phone.shell("mkdir -p /product/overlay")
    for name, directory in (("default-permissions-karbyn.xml", "default-permissions"),
                            ("initial-package-state-karbyn.xml", "sysconfig")):
        phone.shell(f"mkdir -p /product/etc/{directory}")
        phone.push(KARBYN / "permissions" / name, f"/product/etc/{directory}/{name}")
    for _, overlay in make_overlays():
        phone.push(overlay, f"/product/overlay/{overlay.name}")
    for app, name, directory in APPS:
        apk = BUILD / app / "apk" / f"{name}.apk"
        if app in SYSTEM_SIGNED:
            sign(apk, PREVIEW / apk.name)
            apk = PREVIEW / apk.name
        phone.shell(f"mkdir -p {directory}/{name}")
        phone.push(apk, f"{directory}/{name}/{name}.apk")
        for allowed in (KARBYN / "apps").glob(f"*/permissions/privapp-permissions-karbyn-{app}.xml"):
            phone.push(allowed, f"/product/etc/permissions/{allowed.name}")


def configure(phone):
    print(f"{phone.name}: settings", flush=True)
    for app, _, _ in APPS:
        # An OS build does this in advance.
        phone.shell(f"cmd package compile -m speed -f {package_name(app)}")
        # Only new phones read our file with the default permissions.
        phone.shell(f"pm grant {package_name(app)} android.permission.POST_NOTIFICATIONS")
    for package in UNWANTED:
        phone.shell(f"pm disable-user --user 0 {package}")
    phone.shell("pm grant os.karbyn.store android.permission.INTERNET")
    for role, package in ROLES.items():
        phone.shell(f"cmd role add-role-holder android.app.role.{role} {package}")
    theme = "android.theme.customization"
    colors = json.dumps({f"{theme}.system_palette": ACCENT, f"{theme}.accent_color": ACCENT,
                         f"{theme}.color_source": "preset", f"{theme}.theme_style": "TONAL_SPOT"})
    phone.shell(f"settings put secure theme_customization_overlay_packages '{colors}'")
    phone.shell("cmd notification allow_listener os.karbyn.home/os.karbyn.home.Dots;"
                "cmd overlay enable --user 0 os.karbyn.preview.clock;"
                "cmd overlay enable --user 0 os.karbyn.preview.telecom;"
                "cmd overlay enable --user 0 os.karbyn.preview.systemui;"
                "cmd uimode night yes;"
                "cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.gestural;"
                "settings put system screen_off_timeout 1800000;"
                "settings put system time_12_24 24")
    # The system writes down which apps are switched off only after a while.
    time.sleep(12)
    preferences = write_text("settings.xml", "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n"
                             f'<map>\n    <string name="relays">10.0.2.2:{RELAY_PORT}/{code()}\n</string>\n'
                             "</map>\n")
    directory = "/data/data/os.karbyn.calls/shared_prefs"
    phone.adb("push", preferences, "/data/local/tmp/settings.xml")
    phone.shell(f"owner=$(stat -c %U /data/data/os.karbyn.calls); mkdir -p {directory};"
                f"mv /data/local/tmp/settings.xml {directory}/; chown -R $owner:$owner {directory};"
                f"chmod 771 {directory}; chmod 660 {directory}/settings.xml; restorecon -R {directory}")


def update(phone):
    if not phone.is_running():
        phone.launch("-no-window", "-no-audio")
    phone.wait()
    phone.make_writable()
    install(phone)
    for app, name, directory in APPS:
        # Installed over the system's copy, which it would hide.
        package = package_name(app)
        if "/data/app/" in phone.shell(f"pm path {package}"):
            phone.adb("install", "-r", BUILD / app / "apk" / f"{name}.apk")
    phone.shell("rm -rf /data/system/package_cache/*")
    phone.reboot()
    configure(phone)
    phone.reboot()
    print(f"{phone.name}: updated", flush=True)


def package_name(app):
    return "os.karbyn." + {"safeshare": "share"}.get(app, app)


def code():
    if not CODE.exists():
        CODE.write_text(secrets.token_urlsafe(12))
    return CODE.read_text()


def sent_sms(phone):
    rows = phone.shell("content query --uri content://sms --projection _id:type:body")
    # A new row starts with its number, so texts may have several lines.
    return {int(match[1]): match[3] for match in re.finditer(
        r"^Row: \d+ _id=(\d+), type=(\d+), body=(.*?)(?=^Row: \d+ _id=|\Z)", rows, re.M | re.S)
        if match[2] in ("2", "4", "5", "6")}


async def carry_sms(phones):
    """The emulated phones have no network between them, so take over from the sent box."""
    known = {phone.port: set(await asyncio.to_thread(sent_sms, phone)) for phone in phones}
    while (running := [await asyncio.to_thread(phone.is_running) for phone in phones]) != NONE:
        if not all(running):
            await asyncio.sleep(1)
            continue
        for sender, receiver in (phones, reversed(phones)):
            await asyncio.to_thread(sender.make_root)
            texts = await asyncio.to_thread(sent_sms, sender)
            for number in sorted(set(texts) - known[sender.port]):
                known[sender.port].add(number)
                await asyncio.to_thread(receiver.adb, "emu", "sms", "send", sender.port,
                                        texts[number].rstrip("\n"))
        await asyncio.sleep(1)


def changed_internet_access(phone):
    """The apps whose internet permission was given or taken, with the time of each change."""
    lines = phone.shell("logcat -d -b events -v epoch -s sysui_multi_action | "
                        "grep android.permission.INTERNET")
    return re.findall(r"^\s*([\d.]+) .*,806,([\w.]+),\d+,android\.permission\.INTERNET", lines, re.M)


def allow_internet(phone, known):
    """GrapheneOS gives new apps internet access, and the firewall takes it from some."""
    lines = phone.shell("pm list packages -3 -i | grep installer=os.karbyn.store")
    for package in re.findall(r"^package:(\S+)", lines, re.M):
        if package not in known:
            known.add(package)
            # The mark means that somebody has decided in the firewall.
            phone.shell(f"dumpsys package {package} | grep -q 'INTERNET: granted=.*USER_SET' || "
                        f"pm grant {package} android.permission.INTERNET")


async def enforce_internet(phone):
    """GrapheneOS tells the kernel about a change at once, Android only when an app is installed."""
    known = set(await asyncio.to_thread(changed_internet_access, phone))
    allowed = set()
    while [await asyncio.to_thread(other.is_running) for other in PHONES] != NONE:
        await asyncio.to_thread(allow_internet, phone, allowed)
        for change in await asyncio.to_thread(changed_internet_access, phone):
            if change not in known:
                known.add(change)
                await asyncio.to_thread(
                    phone.shell, f"uid=$(pm list packages -U {change[1]} | grep '{change[1]} ' | "
                    "sed 's/.*uid://'); am broadcast -a android.intent.action.PACKAGE_ADDED "
                    f"-p android -d package:{change[1]} --ei android.intent.extra.UID $uid "
                    "--ez android.intent.extra.REPLACING true")
        await asyncio.sleep(1)


async def pair(phones):
    """So that encrypted SMS and calls can be tried at once. Only the first time."""
    if all([await asyncio.to_thread(pairing.is_paired, phone) for phone in phones]):
        return
    print("connecting Ala and Ola in Karbyn SMS, please do not touch the phones", flush=True)
    try:
        await asyncio.to_thread(pairing.pair, *phones, SDK)
        print("connected", flush=True)
    except (ImportError, RuntimeError) as error:
        print(f"not connected: {error}. Start again to repeat this.", flush=True)


async def serve(phones):
    loop = asyncio.get_running_loop()
    transport, server = await loop.create_datagram_endpoint(
        lambda: relay.Relay(code()), local_addr=("127.0.0.1", RELAY_PORT))
    carrying = asyncio.gather(carry_sms(phones), *map(enforce_internet, phones))
    await pair(phones)
    print("both phones are ready, close their windows to end", flush=True)
    while not carrying.done():
        await asyncio.wait([carrying], timeout=5)
        server.expire()
    transport.close()
    carrying.result()


def is_served():
    """An earlier start command still runs because one of the phones stayed open."""
    with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as test:
        try:
            test.bind(("127.0.0.1", RELAY_PORT))
        except OSError:
            return True
    return False


def start():
    if not all(phone.directory.exists() for phone in PHONES):
        sys.exit("run preview.py setup first")
    closed = [phone for phone in PHONES if not phone.is_running()]
    for phone in closed:
        phone.launch()
    for phone in closed:
        phone.wait()
        phone.shell("wm dismiss-keyguard; input keyevent 3")
        phone.hide_developer_notices()
    if is_served():
        print("both phones are ready", flush=True)
        return
    if sys.platform == "win32":
        # The default event loop on Windows stops reading after the first unreachable client.
        asyncio.set_event_loop_policy(asyncio.WindowsSelectorEventLoopPolicy())
    try:
        asyncio.run(serve(PHONES))
    except KeyboardInterrupt:
        pass


def stop():
    for phone in PHONES:
        phone.shell("sync")
        phone.adb("emu", "kill")


def main(arguments):
    if not ADB.exists():
        sys.exit("ANDROID_HOME has to be set")
    if arguments in (["setup"], ["update"]) and "JAVA_HOME" not in os.environ:
        sys.exit("JAVA_HOME has to be set")
    if arguments == ["setup"]:
        if IMAGE is None:
            sys.exit("the system image is missing, see docs/development.md")
        fetch_keys()
        for phone in PHONES:
            setup(phone)
            phone.adb("emu", "kill")
            time.sleep(8)
    elif arguments == ["update"]:
        for phone in PHONES:
            update(phone)
    elif arguments in ([], ["start"]):
        start()
    elif arguments == ["stop"]:
        stop()
    else:
        sys.exit(__doc__)


if __name__ == "__main__":
    main(sys.argv[1:])

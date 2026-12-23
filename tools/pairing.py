"""Pair the two emulated phones in Karbyn SMS, the way two people with phones would do it.

The emulator takes pictures of one phone's codes and hangs them on a wall in front of the other
phone's camera. Needs Pillow.
"""

import re
import shutil
import tempfile
import time
from pathlib import Path

PACKAGE = "os.karbyn.messages"
ROOM = "emulator/resources/macros/Walk_to_image_room"
SCAN_SECONDS = 180


def is_paired(phone):
    return "Row:" in phone.shell(f"content query --uri content://{PACKAGE}.people")


def nodes(phone):
    """What is on the screen: id, class and the corners."""
    dump = phone.shell("uiautomator dump /data/local/tmp/screen.xml >/dev/null 2>&1; "
                       "cat /data/local/tmp/screen.xml; rm -f /data/local/tmp/screen.xml")
    found = []
    for node in re.findall(r"<node [^>]*>", dump):
        name = re.search(r'resource-id="(?:[^"]*/)?([^"]*)"', node)[1]
        kind = re.search(r'class="(?:[^"]*\.)?([^"]*)"', node)[1]
        box = tuple(map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node).groups()))
        found.append((name, kind, box))
    return found


def find(phone, wanted, seconds=20):
    """Waits for an element with this id or class."""
    end = time.time() + seconds
    while time.time() < end:
        for name, kind, box in nodes(phone):
            if wanted in (name, kind):
                return box
        time.sleep(0.5)
    return None


def tap(phone, wanted):
    box = find(phone, wanted)
    if box is None:
        raise RuntimeError(f"{phone.name}: {wanted} is not on the screen")
    phone.shell(f"input tap {(box[0] + box[2]) // 2} {(box[1] + box[3]) // 2}")
    time.sleep(1)


def answer(phone, text):
    """Fills in the question on the screen."""
    tap(phone, "EditText")
    phone.shell(f"input text {text}")
    tap(phone, "button1")


def photograph(phone, directory):
    """The code changes all the time. Collects its parts until no new one comes."""
    from PIL import Image

    box = find(phone, "code")
    parts, last_new = {}, time.time()
    while time.time() - last_new < 12:
        for old in directory.glob("Screenshot*"):
            old.unlink()
        phone.adb("emu", "screenrecord", "screenshot", directory)
        time.sleep(0.2)
        for file in directory.glob("Screenshot*"):
            with Image.open(file) as screen:
                code = screen.convert("L").crop(box)
            key = code.resize((90, 90)).point(lambda value: 255 * (value > 127)).tobytes()
            if key not in parts:
                # Scanners need a white frame.
                poster = Image.new("RGB", (code.width * 5 // 4,) * 2, "white")
                poster.paste(code, (code.width // 8, 0))
                parts[key] = directory / f"{phone.name}{len(parts)}.png"
                poster.save(parts[key])
                last_new = time.time()
    return list(parts.values())


def scan(phone, posters, sdk):
    """Shows the parts to the camera, one after the other, until the phone asks for a name."""
    phone.adb("emu", "automation", "play", sdk / ROOM)
    time.sleep(12)
    end = time.time() + SCAN_SECONDS
    while time.time() < end:
        for poster in posters:
            phone.adb("emu", "virtualscene-image", "wall", poster)
            time.sleep(1.5)
        if find(phone, "EditText", 1):
            return
    raise RuntimeError(f"{phone.name} could not read the code")


def pair(first, second, sdk):
    directory = Path(tempfile.mkdtemp())
    try:
        for phone in (first, second):
            for permission in ("CAMERA", "SEND_SMS", "RECEIVE_SMS"):
                phone.shell(f"pm grant {PACKAGE} android.permission.{permission}")
            phone.shell(f"input keyevent 224; wm dismiss-keyguard; am force-stop {PACKAGE};"
                        f"am start -W -n {PACKAGE}/.PairActivity")
            if find(phone, "EditText", 4):
                answer(phone, phone.port)
        tap(first, "primary")
        codes = photograph(first, directory)
        tap(second, "secondary")
        scan(second, codes, sdk)
        answer(second, first.name.title())
        codes = photograph(second, directory)
        tap(first, "primary")
        scan(first, codes, sdk)
        answer(first, second.name.title())
        time.sleep(5)
    finally:
        for phone in (first, second):
            phone.shell("input keyevent 3")
        shutil.rmtree(directory, ignore_errors=True)

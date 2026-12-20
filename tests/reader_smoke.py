"""Smoke test using only the built-in sample on an English Android emulator."""
from pathlib import Path
from subprocess import check_output
import re
import time
import xml.etree.ElementTree as ET


def adb(*args):
    return check_output(["adb", *map(str, args)])


def capture(name):
    time.sleep(1.5)
    path = Path("screens", name)
    path.with_suffix(".png").write_bytes(adb("exec-out", "screencap", "-p"))
    adb("shell", "uiautomator", "dump", "/sdcard/window.xml")
    data = adb("exec-out", "cat", "/sdcard/window.xml")
    path.with_suffix(".xml").write_bytes(data)
    return list(ET.fromstring(data).iter("node"))


def tap(nodes, label):
    for node in nodes:
        if label in (node.get("text"), node.get("content-desc")):
            x, y, right, bottom = map(int, re.findall(r"\d+", node.get("bounds")))
            adb("shell", "input", "tap", (x + right) // 2, (y + bottom) // 2)
            return
    raise AssertionError((label, [n.get("text") for n in nodes]))


if __name__ == "__main__":
    try:
        adb("shell", "am", "start", "-W", "-n", "app.folio.preview.studio.reader/app.folio.Reader")
        time.sleep(3)
        home = capture("home")
        tap(home, "Continue Listening")
        player = capture("player")
        tap(player, "Read Along")
        reader = capture("reader")
        tap(reader, "Read Along")
        expanded = capture("expanded")
        tap(expanded, "Sentences")
        adb("shell", "settings", "put", "system", "accelerometer_rotation", 0)
        adb("shell", "settings", "put", "system", "user_rotation", 1)
        tap(capture("landscape"), "Audio")
        tap(capture("landscape-player"), "Home")
        tap(capture("landscape-home"), "Library")
        capture("landscape-library")
    finally:
        Path("screens/crash.txt").write_bytes(adb("logcat", "-d", "-b", "crash"))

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
        setup = capture("language-setup")
        assert any("main language" in n.get("text", "") for n in setup), "First-launch language prompt missing"
        choice = next(n for n in setup if n.get("content-desc","").startswith("Main language:"))
        tap(setup, choice.get("content-desc"))
        languages = capture("language-search")
        assert any("Search languages" in (n.get("text","")+" "+n.get("hint","")) for n in languages), "Language search is missing"
        assert any("Español" in n.get("text","") for n in languages), "Popular native language labels are missing"
        tap(languages, "Cancel")
        setup = capture("language-setup-return")
        if not any(n.get("text") == "Continue" for n in setup):
            adb("shell", "input", "swipe", 200, 650, 200, 200, 350)
            setup = capture("language-setup-options")
        tap(setup, "Continue")
        time.sleep(3)
        home = capture("home")
        assert not any("main language" in n.get("text", "") for n in home), "Setup repeated after save"
        tap(home, "Continue Listening")
        player = capture("player")
        tap(player, "Read Along")
        reader = capture("reader")
        tap(reader, "Read Along")
        expanded = capture("expanded")
        tap(expanded, "Sentences")
        adb("shell", "settings", "put", "system", "accelerometer_rotation", 0)
        adb("shell", "settings", "put", "system", "user_rotation", 1)
        wide = capture("landscape")
        assert any("sun was still" in node.get("text", "") for node in wide), "Reading viewport hidden"
        tap(wide, "Audio")
        wide_player = capture("landscape-player")
        assert any(node.get("content-desc") == "Play" for node in wide_player), "Audio controls hidden"
        tap(wide_player, "Home")
        tap(capture("landscape-home"), "Library")
        library = capture("landscape-library")
        assert any("Lighthouse" in n.get("text", "") for n in library), "Library list hidden"
    finally:
        Path("screens/crash.txt").write_bytes(adb("logcat", "-d", "-b", "crash"))

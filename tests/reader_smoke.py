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
        launch=("shell","am","start","-W","-a","android.intent.action.MAIN","-c","android.intent.category.LAUNCHER","-n","app.folio.preview.studio.reader/app.folio.Reader")
        adb(*launch)
        time.sleep(3)
        setup=capture("language-setup")
        assert any(n.get("content-desc","").startswith("Main language:") for n in setup)
        tap(setup,"Continue")
        library=capture("first-library")
        tap(library,"The Lighthouse Keeper")
        adb("shell","input","keyevent",3)
        adb(*launch)
        library=capture("reopened-library")
        assert any(n.get("text")=="Last read" for n in library)
        tap(library,"The Lighthouse Keeper")
        reader = capture("reader")
        labels = {n.get("content-desc") for n in reader}
        assert {"Library", "Audio", "Tools", "+ Add"} <= labels, labels
        assert not any("Demo" in n.get("text", "") or "main language" in n.get("text", "") for n in reader)
        tap(reader,"Tools")
        for i in range(8):
            tools = capture("tools")
            if any(n.get("text")=="Settings" for n in tools):
                break
            adb("shell","input","swipe",500,1400,500,500,400)
        tap(tools,"Settings")
        tap(capture("settings"),"Test character voices")
        test=capture("test-voices")
        assert any(n.get("text")=="Play" for n in test)
        adb("shell","input","keyevent",4)
        tap(capture("return"),"+ Add")
        capture("add")
        adb("shell","input","keyevent",4)
        adb("shell", "settings", "put", "system", "accelerometer_rotation", 0)
        adb("shell", "settings", "put", "system", "user_rotation", 1)
        wide = capture("landscape")
        assert any("sun was still" in node.get("text", "") for node in wide), "Reading viewport hidden"
        tap(wide, "Library")
        library = capture("landscape-library")
        assert any("Lighthouse" in n.get("text", "") for n in library), "Library list hidden"
        for layout in ("Grid", "Bookshelf", "List"):
            assert any(n.get("content-desc") == layout+" layout" for n in library), "Missing layout switch: "+layout
        tap(library, "Bookshelf layout")
        spines = capture("library-bookshelf")
        assert any("Lighthouse" in (n.get("text","")+" "+n.get("content-desc","")) for n in spines), "Real book spine missing"
        assert any(n.get("content-desc") == "Bookshelf layout" and n.get("selected") == "true" for n in spines), "Bookshelf not selected"
        tap(spines, "Grid layout")
        grid = capture("library-grid")
        assert any("Lighthouse" in (n.get("text","")+" "+n.get("content-desc","")) for n in grid), "Grid book missing"
        assert any(n.get("content-desc") == "Grid layout" and n.get("selected") == "true" for n in grid), "Grid not selected"
        tap(grid, "List layout")
        restored = capture("library-list-restored")
        assert any("Lighthouse" in n.get("text","") for n in restored), "List book missing"
        assert any(n.get("content-desc") == "List layout" and n.get("selected") == "true" for n in restored), "List not selected"
    finally:
        Path("screens/crash.txt").write_bytes(adb("logcat", "-d", "-b", "crash"))

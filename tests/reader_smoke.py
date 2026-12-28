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
        assert not any("Install missing language resources" in n.get("text","") or "Make Folio yours" in n.get("text","") or "Wi-Fi only" in n.get("text","") for n in setup), "Old crowded onboarding still visible"
        choice = next(n for n in setup if n.get("content-desc","").startswith("Main language:"))
        tap(setup, choice.get("content-desc"))
        languages = capture("language-search")
        assert any("Search languages" in (n.get("text","")+" "+n.get("hint","")) for n in languages), "Language search is missing"
        assert any("Español" in n.get("text","") for n in languages), "Popular native language labels are missing"
        french=next(n.get("text") for n in languages if "Français" in n.get("text","") and "French" in n.get("text",""))
        tap(languages, french)
        setup=capture("language-french")
        assert not any("Offline dictionary:" in n.get("text","") for n in setup), "Download details appeared before language confirmation"
        tap(setup,"Continue")
        resources=capture("language-starter-offer")
        message=" ".join(n.get("text","") for n in resources)
        assert "Offline dictionary:" in message and "Offline translator:" in message and "Standard voices:" in message, "Missing starter resource details"
        assert "1129 standard voices" not in message and "Siwis" in message, "Unexpected voice selection"
        tap(resources,"Change language")
        languages=capture("language-change")
        english=next(n.get("text") for n in languages if n.get("text","").startswith("English"))
        tap(languages,english)
        setup=capture("language-setup-return")
        tap(setup,"Continue")
        time.sleep(3)
        home = capture("home")
        assert not any("main language" in n.get("text", "") for n in home), "Setup repeated after save"
        tap(home, "Add document")
        imports=capture("illustrated-import-menu")
        for label in ("Open a file","Paste text","Discover books","Scan phone downloads","Import multiple files"):
            assert any(n.get("text","")==label for n in imports), "Missing import action: "+label
        adb("shell","input","keyevent",4)
        home=capture("home-after-import-sheet")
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

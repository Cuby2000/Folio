"""Ensure every visual in the gallery is included and the APK has the exact checked assets."""
from pathlib import Path
import re
import sys
import zipfile

ROOT = Path(__file__).resolve().parents[1]
visual_dir = ROOT / "app/src/main/assets/visual"
java = (ROOT / "app/src/main/java/app/folio/VisualAssets.java").read_text()
ids = re.findall(r'new Item\("([^"]+)"', java)
assert len(ids) == len(set(ids)) == 9, ids
files = {name: (visual_dir / (name + ".jpg")).read_bytes() for name in ids}
for name, content in files.items():
    assert len(content) > 1000 and content[:2] == b"\xff\xd8" and content[-2:] == b"\xff\xd9", name
assert sum(map(len, files.values())) < 1_000_000
if len(sys.argv) > 1:
    with zipfile.ZipFile(sys.argv[1]) as apk:
        for name, content in files.items():
            assert apk.read("assets/visual/" + name + ".jpg") == content, name
print(f"Verified {len(files)} bundled visuals ({sum(map(len, files.values())):,} bytes)")

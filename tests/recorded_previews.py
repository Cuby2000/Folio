"""Check every built-in Play button has a distinct, playable, directly seekable MP3."""
import array
import hashlib
import pathlib
import re
import subprocess
import sys
import zipfile

ROOT = pathlib.Path(__file__).resolve().parents[1]
JAVA = ROOT / "app/src/main/java/app/folio"


def values(source, name):
    text = (JAVA / source).read_text(encoding="utf-8")
    match = re.search(rf"\b{name}\s*=\s*\{{([^}}]+)\}}", text)
    return [v.strip().strip('"') for v in match.group(1).split(",")]


def paths():
    for language in values("Director.java", "LANGUAGES"):
        for speaker in values("Director.java", "selectable"):
            yield f"qwen/{language}-{speaker}.mp3"
    for speaker in values("NaturalVoices.java", "IDS"):
        yield f"kokoro/{speaker}.mp3"
    for speaker in [*range(200, 220), 230, 100, 101, 102, 103]:
        yield f"{speaker}.mp3"


def verify(apk):
    seen = {}
    with zipfile.ZipFile(apk) as z:
        for path in paths():
            entry = z.getinfo("assets/previews/" + path)
            assert entry.compress_type == zipfile.ZIP_STORED, path
            data = z.read(entry)
            pcm = subprocess.run(
                ["ffmpeg", "-v", "error", "-xerror", "-i", "pipe:0",
                 "-ac", "1", "-ar", "16000", "-f", "s16le", "pipe:1"],
                input=data, check=True, stdout=subprocess.PIPE,
            ).stdout
            samples = array.array("h", pcm)
            if sys.byteorder == "big":
                samples.byteswap()
            assert 0.6 <= len(samples) / 16000 <= 60, path
            assert sum(abs(v) > 150 for v in samples) > 1600, path
            digest = hashlib.sha256(pcm).digest()
            assert digest not in seen, (path, seen.get(digest))
            seen[digest] = path
    print(f"Verified {len(seen)} distinct offline voice previews")


if __name__ == "__main__":
    verify(sys.argv[1])

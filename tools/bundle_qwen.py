"""Download pinned, redistributable Qwen model at build time; verify APK contains it."""
import hashlib
import pathlib
import subprocess
import sys
import zipfile

ROOT = pathlib.Path(__file__).resolve().parents[1]
ASSET_DIR = ROOT / "app/src/main/assets/studio"
ASSET = ROOT / "build/qwen/qwen.gguf"
CHUNK = 64 * 1024 * 1024
SIZE = 1569079808
SHA = "c75ace85fa79a897d2b0f6fa05aa9e5ffd6abb869e556f7cf66b35cf87ad12f1"
URL = "https://huggingface.co/sakasegawa/Qwen3-TTS-12Hz-1.7B-CustomVoice-GGUF/resolve/main/Qwen3-TTS-12Hz-1.7B-CustomVoice-Q5_K.gguf"
def digest(stream):
    h = hashlib.sha256()
    while data := stream.read(4 * 1024 * 1024):
        h.update(data)
    return h.hexdigest()
def valid(path):
    if not path.is_file() or path.stat().st_size != SIZE:
        return False
    with path.open("rb") as stream:
        return digest(stream) == SHA
def chunk_name(index):
    return f"qwen-{index:03d}.gguf"

def expected_chunks():
    return [(chunk_name(i), min(CHUNK, SIZE - i * CHUNK))
            for i in range((SIZE + CHUNK - 1) // CHUNK)]

if len(sys.argv) == 3 and sys.argv[1] == "--check-apk":
    with zipfile.ZipFile(sys.argv[2]) as apk:
        for path in ("lib/arm64-v8a/libdirector.so", "assets/studio/Qwen-LICENSE.txt", "assets/studio/Qwen-NOTICE.txt"):
            if not apk.getinfo(path).file_size:
                raise RuntimeError("Empty Qwen component: " + path)
        h = hashlib.sha256()
        for name, size in expected_chunks():
            info = apk.getinfo("assets/studio/" + name)
            if info.file_size != size or info.compress_type != zipfile.ZIP_STORED:
                raise RuntimeError("Invalid packaged Qwen chunk: " + name)
            with apk.open(info) as stream:
                while data := stream.read(4 * 1024 * 1024):
                    h.update(data)
        if h.hexdigest() != SHA:
            raise RuntimeError("Packaged Qwen checksum mismatch")
    print("Verified included Qwen model in APK")
else:
    ASSET.parent.mkdir(parents=True, exist_ok=True)
    if not valid(ASSET):
        temp = ASSET.with_suffix(".part")
        try:
            subprocess.run(["curl", "--fail", "--location", "--retry", "4", "--retry-all-errors",
                            "--connect-timeout", "30", "--max-time", "1800", "--output", str(temp), URL], check=True)
            if not valid(temp):
                raise RuntimeError("Qwen model checksum or size mismatch")
            temp.replace(ASSET)
        finally:
            temp.unlink(missing_ok=True)
    ASSET_DIR.mkdir(parents=True, exist_ok=True)
    for old in ASSET_DIR.glob("*.gguf"):
        old.unlink()
    with ASSET.open("rb") as stream:
        for name, size in expected_chunks():
            remaining = size
            with (ASSET_DIR / name).open("wb") as out:
                while remaining:
                    data = stream.read(min(remaining, 4 * 1024 * 1024))
                    if not data:
                        raise RuntimeError("Unexpected end of Qwen model")
                    out.write(data)
                    remaining -= len(data)
        if stream.read(1):
            raise RuntimeError("Unexpected extra Qwen model data")
    # Leave only small assets in Gradle's input tree, and reclaim the source copy.
    ASSET.unlink()
    license_path = ASSET_DIR / "Qwen-LICENSE.txt"
    subprocess.run(["curl", "--fail", "--location", "--retry", "3", "--output", str(license_path),
                    "https://www.apache.org/licenses/LICENSE-2.0.txt"], check=True)
    (ASSET_DIR / "Qwen-NOTICE.txt").write_text(
        "Qwen3-TTS-12Hz-1.7B-CustomVoice, copyright Qwen team. Apache License 2.0.\n"
        "Converted to GGUF and quantized Q5_K by sakasegawa for speech.cpp.\n"
        + URL + "\nSHA-256: " + SHA + "\n", encoding="utf-8")
    print("Verified bundled Qwen Q5_K model")

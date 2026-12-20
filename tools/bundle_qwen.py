"""Download pinned, redistributable Qwen model at build time; verify APK contains it."""
import hashlib
import pathlib
import subprocess
import sys
import zipfile

ROOT = pathlib.Path(__file__).resolve().parents[1]
ASSET = ROOT / "app/src/main/assets/studio/qwen.gguf"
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
if len(sys.argv) == 3 and sys.argv[1] == "--check-apk":
    with zipfile.ZipFile(sys.argv[2]) as apk:
        info = apk.getinfo("assets/studio/qwen.gguf")
        assert info.file_size == SIZE and info.compress_type == zipfile.ZIP_STORED
        with apk.open(info) as stream:
            assert digest(stream) == SHA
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
    license_path = ASSET.parent / "Qwen-LICENSE.txt"
    subprocess.run(["curl", "--fail", "--location", "--retry", "3", "--output", str(license_path),
                    "https://www.apache.org/licenses/LICENSE-2.0.txt"], check=True)
    (ASSET.parent / "Qwen-NOTICE.txt").write_text(
        "Qwen3-TTS-12Hz-1.7B-CustomVoice, copyright Qwen team. Apache License 2.0.\n"
        "Converted to GGUF and quantized Q5_K by sakasegawa for speech.cpp.\n"
        + URL + "\nSHA-256: " + SHA + "\n", encoding="utf-8")
    print("Verified bundled Qwen Q5_K model")

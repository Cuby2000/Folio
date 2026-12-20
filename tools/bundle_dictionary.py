"""Build a compact Spanish-to-Spanish offline dictionary from Spanish Wiktionary."""
import gzip
import hashlib
import html
import json
import pathlib
import re
import shutil
import sqlite3
import subprocess
import sys
import tempfile
import unicodedata
import urllib.parse
import urllib.request
import zipfile

ROOT = pathlib.Path(__file__).resolve().parents[1]
PAGE = "https://kaikki.org/eswiktionary/rawdata.html"
ASSET = "dictionary/es.sqlite.gz"
NOTICE = "dictionary/es-NOTICE.txt"
WORDS = ("casa", "agua", "amor", "leer", "hábito")
MIN_WORDS = 20000
MAX_PACK = 160 * 1024 * 1024

def check(path):
    with sqlite3.connect(f"file:{path}?mode=ro", uri=True) as db:
        assert db.execute("PRAGMA quick_check").fetchone()[0] == "ok"
        count = db.execute("SELECT count(DISTINCT word) FROM entries").fetchone()[0]
        assert count >= MIN_WORDS, f"Insufficient Spanish dictionary coverage: {count}"
        for word in WORDS:
            assert db.execute("SELECT 1 FROM entries WHERE word=? AND length(definition)>0 LIMIT 1", (word,)).fetchone(), word
    print(f"Verified {count:,} Spanish headwords")

def unpack(stream, dest):
    with gzip.GzipFile(fileobj=stream) as source, dest.open("wb") as out:
        shutil.copyfileobj(source, out, 1024 * 1024)

def build():
    req = urllib.request.Request(PAGE, headers={"User-Agent": "FolioDictionaryBuild/1.0"})
    with urllib.request.urlopen(req, timeout=45) as response:
        page = response.read(2_000_000).decode("utf-8")
    links = re.findall(r'''href=["']([^"']+\.jsonl\.gz)["']''', page, re.I)
    candidates = [urllib.parse.urljoin(PAGE, html.unescape(x)) for x in links]
    source = next((x for x in candidates if urllib.parse.urlparse(x).scheme == "https" and urllib.parse.urlparse(x).hostname == "kaikki.org" and "error" not in x.lower()), None)
    if not source:
        raise RuntimeError("Spanish dictionary source missing")
    with tempfile.TemporaryDirectory() as temp:
        folder = pathlib.Path(temp)
        archive = folder / "es.jsonl.gz"
        subprocess.run(["curl", "--fail", "--location", "--retry", "4", "--retry-all-errors", "--connect-timeout", "30", "--max-time", "600", "--max-filesize", "500000000", "--output", str(archive), source], check=True)
        digest = hashlib.sha256()
        with archive.open("rb") as stream:
            while chunk := stream.read(1024 * 1024):
                digest.update(chunk)
        db_path = folder / "es.sqlite"
        with sqlite3.connect(db_path) as db:
            db.execute("PRAGMA journal_mode=OFF")
            db.execute("CREATE TABLE entries(word TEXT NOT NULL, definition TEXT NOT NULL)")
            batch = []
            with gzip.open(archive, "rt", encoding="utf-8") as stream:
                for line in stream:
                    if len(line) > 2_000_000:
                        continue
                    try:
                        obj = json.loads(line)
                    except json.JSONDecodeError:
                        continue
                    if obj.get("lang_code") != "es":
                        continue
                    word = unicodedata.normalize("NFC", str(obj.get("word", "")).strip().lower())
                    if not word or len(word) > 80:
                        continue
                    glosses = []
                    for sense in obj.get("senses", []):
                        gloss = sense.get("glosses") or []
                        if gloss and isinstance(gloss[-1], str):
                            value = gloss[-1].strip()
                            if value and value not in glosses:
                                glosses.append(value[:2000])
                        if len(glosses) >= 12:
                            break
                    if not glosses:
                        continue
                    pos = str(obj.get("pos", ""))[:80]
                    definition = (pos + "\n" if pos else "") + "\n".join(f"{i}. {v}" for i, v in enumerate(glosses, 1))
                    batch.append((word, definition))
                    if len(batch) >= 5000:
                        db.executemany("INSERT INTO entries VALUES (?, ?)", batch)
                        batch.clear()
                db.executemany("INSERT INTO entries VALUES (?, ?)", batch)
            db.execute("CREATE INDEX words ON entries(word)")
        check(db_path)
        dest = ROOT / "app/src/main/assets" / ASSET
        dest.parent.mkdir(parents=True, exist_ok=True)
        with db_path.open("rb") as stream, gzip.open(dest, "wb", compresslevel=6) as output:
            shutil.copyfileobj(stream, output, 1024 * 1024)
        assert dest.stat().st_size < MAX_PACK, "Dictionary exceeds APK size budget"
        (ROOT / "app/src/main/assets" / NOTICE).write_text(
            "Spanish Wiktionary contributors (https://es.wiktionary.org/). "
            "CC BY-SA 4.0: https://creativecommons.org/licenses/by-sa/4.0/\n"
            "Source: Kaikki / Wiktextract: " + PAGE + "\n"
            "Archive: " + source + "\nSHA-256: " + digest.hexdigest() + "\n"
            "Adapted for Folio: Spanish-only words and glosses, normalized headwords, "
            "limited senses and compact SQLite indexing. Dictionary data remains CC BY-SA 4.0. "
            "Original entry and contributors/history: https://es.wiktionary.org/wiki/<word> .\n",
            encoding="utf-8")
        print(f"Bundled dictionary: {dest.stat().st_size / 1e6:.1f} MB")

if __name__ == "__main__":
    if len(sys.argv) == 3 and sys.argv[1] == "--check-apk":
        with tempfile.TemporaryDirectory() as temp, zipfile.ZipFile(sys.argv[2]) as apk:
            assert apk.getinfo("assets/" + ASSET).file_size < MAX_PACK
            assert apk.read("assets/" + NOTICE)
            path = pathlib.Path(temp) / "es.sqlite"
            with apk.open("assets/" + ASSET) as stream:
                unpack(stream, path)
            check(path)
    else:
        build()

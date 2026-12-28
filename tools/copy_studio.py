"""One-time local transfer between the two debuggable Folio previews, before first launch.

Use a trusted computer and USB cable. Install both APKs and close Studio after pausing
speech and stopping generation and downloads. Do not open Folio Reader yet. Run
python tools/copy_studio.py with Android platform-tools on PATH. No cloud storage,
root access or private key is involved. The source app remains installed.
"""
import subprocess
import sys

SOURCE = "app.folio.preview.studio"
DEST = "app.folio.preview.studio.reader"


def shell(command):
    return subprocess.check_output(["adb", "shell", "-T", command], text=True).strip()


def inside(package, script):
    return f"run-as {package} sh -c '{script}'"


def copy():
    # run-as is supported only for debuggable APKs. Refuse a used destination.
    for package in (SOURCE, DEST):
        shell(inside(package, "pwd"))
        if shell(f"pidof {package} || true"):
            sys.exit(f"Close {package} first. No files copied.")
    check = "for d in files no_backup shared_prefs; do if test -d $d; then ls -A $d; fi; done"
    if shell(inside(DEST, check)):
        sys.exit("Folio Reader already contains data. Refusing to overwrite it.")
    prefs = "state books vocabulary bookTrash imports Reader"
    files = "files no_backup " + " ".join(f"shared_prefs/{key}.xml" for key in prefs.split())
    entries = shell(inside(SOURCE, f"for f in {files}; do if test -e $f; then echo $f; fi; done")).splitlines()
    if "shared_prefs/state.xml" not in entries or not set(entries).issubset(files.split()):
        sys.exit("Cannot find a valid Studio library.")
    paths = " ".join(entries)
    # Keep the stream on the phone and use a staging directory. Check all regular
    # files before making them visible. Never restore jobs or permission grants.
    stage = "transfer-117"
    shell(inside(DEST, f"mkdir {stage}"))
    pack = inside(SOURCE, f"tar -cf - {paths}")
    unpack = inside(DEST, f"cd {stage} && tar -xf -")
    shell(f"set -o pipefail; {pack} | {unpack}")
    manifest = f'find {paths} -type f -exec sha256sum {{}} \\; | sort | sha256sum'
    if shell(inside(SOURCE, manifest)) != shell(inside(DEST, f"cd {stage} && {manifest}")):
        sys.exit("Verification failed. Source data is unchanged.")
    if shell(inside(DEST, check)):
        sys.exit("Destination changed during transfer. Source data is unchanged.")
    for folder in ("files", "no_backup", "shared_prefs"):
        shell(inside(DEST, f"if test -d {stage}/{folder}; then mkdir -p {folder} && "
                           f"find {stage}/{folder} -mindepth 1 -maxdepth 1 -exec mv {{}} {folder}/ \\;; fi"))
    if shell(inside(SOURCE, manifest)) != shell(inside(DEST, manifest)):
        sys.exit("Final verification failed. Keep the original app.")
    print("Transfer verified. Open Folio Reader. Keep Studio until you check your library.")


if __name__ == "__main__":
    copy()

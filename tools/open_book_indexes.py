"""Build small searchable indexes from official CC0 KBART metadata exports."""
import csv, gzip, pathlib, re, sys
from urllib.parse import urlsplit

def allowed(url):
    try:
        u = urlsplit(url)
        if u.scheme != "https" or u.username or u.port is not None:
            return False
        p = u.path.lower()
        if u.hostname in {"library.oapen.org", "admin.library.oapen.org"}:
            return p.startswith(("/handle/", "/bitstream/", "/server/api/core/bitstreams/"))
        if u.hostname == "hdl.handle.net":
            return bool(re.fullmatch(r"/20\.500\.12657/\d+/?", p))
        return u.hostname in {"www.openbookpublishers.com", "books.openbookpublishers.com", "cdn.openbookpublishers.com"} and p.endswith((".pdf",".epub"))
    except ValueError:
        return False

src, out = map(pathlib.Path, sys.argv[1:3])
rows = {}
with src.open(encoding="utf-8-sig", errors="replace", newline="") as f:
    reader = csv.DictReader(f, delimiter="\t", quoting=csv.QUOTE_NONE)
    for row in reader:
        row = {str(k).lower().strip(): (v or "") for k,v in row.items() if k is not None}
        title = row.get("publication_title","").strip()
        author = row.get("first_author","") or row.get("first_editor","")
        links = [v.strip() for k,v in row.items() if "url" in k or "link" in k]
        url = next((v for v in links if allowed(v)), "")
        if title and url:
            clean = lambda x: re.sub(r"[\t\r\n]+", " ", x)[:1000]
            rows[url] = (clean(title), clean(author), url)
out.parent.mkdir(parents=True, exist_ok=True)
with gzip.open(out,"wt",encoding="utf-8") as f:
    for row in rows.values():
        f.write("\t".join(row)+"\n")
print(out, len(rows), "supported open-access books")
if not rows:
    raise SystemExit("No compatible links in metadata export")

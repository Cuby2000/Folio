"""Build Folio's offline index and three unmodified starter files from a local download cache."""
import csv, gzip, pathlib, re, subprocess, sys
cache = pathlib.Path(sys.argv[1])
cache.mkdir(exist_ok=True, parents=True)
out = pathlib.Path('app/src/main/assets/books')
out.mkdir(exist_ok=True)
def fetch(name, path):
    f = cache/name
    if not f.is_file():
        subprocess.run(['curl','-fLsS','--retry','2','https://www.gutenberg.org/cache/epub/'+path,'-o',str(f)],check=True)
    return f
def pack(name, content):
    (out/(name+'.pack')).write_bytes(gzip.compress(content,mtime=0))
def clean(s):
    return ' '.join(s.split())
rows = []
for book in csv.DictReader(fetch('pg','feeds/pg_catalog.csv').open(encoding='utf-8-sig')):
    num=book['Text#']
    if book['Type']!='Text' or not num.isdigit() or not book['Title']: continue
    author=re.sub(r', (?:ca\. )?\d{3,4}\??-\d{0,4}\??','',book['Authors'])
    title=clean(book['Title'].splitlines()[0]) or clean(book['Title'])
    rows.append('\t'.join([num, title[:240], clean(author)[:160],clean(book['Language'])]))
assert len(rows)>70000
pack('index',('\n'.join(rows)+'\n').encode())
print(len(rows))
for num in ['4507','23','1661']:
    content=fetch(num,num+'/pg'+num+'.txt').read_bytes()
    assert b'*** END OF THE PROJECT GUTENBERG' in content and ('#'+num+']').encode() in content
    pack(num,content)

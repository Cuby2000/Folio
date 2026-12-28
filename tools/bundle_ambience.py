"""Prepare a small, verified offline MP3 library; never fetch during playback."""
import concurrent.futures
import hashlib
import json
import pathlib
import subprocess
import sys
import tempfile
import urllib.parse
import zipfile
import numpy as np

ROOT = pathlib.Path(__file__).resolve().parents[1]
DEST = ROOT / "app/src/main/assets/ambience"
SR = 24000
SOURCES = {
  "rain": "Rain_(1).ogg",
  "thunder": "Rain_and_thunder.ogg",
  "fire": "Campfire_sound_ambience.ogg",
  "cafe": "Cafe_ambiance.ogg",
  "crowd": "Group_discussion_1.ogg",
  "birds": "Birds_chirping_in_a_garden.ogg",
  "forest": "20090610_0_ambience.ogg",
  "ocean": "Oceanwavescrushing.ogg",
  "wind": "Howling_wind.ogg",
  "pond": "Nature_sounds_ambience_in_a_Dordogne_pond.ogg",
  "stream": "Flowing-water-100019.ogg",
  "city": "Sunday_in_the_city_street_noise2.ogg",
  "train": "Train_sounds_from_Iowa_-_Glaneur_de_sons.ogg"
}

def run(args, **kw):
    return subprocess.run(args, check=True, timeout=80, **kw)

def source_url(name):
    digest = hashlib.md5(name.encode()).hexdigest()
    return "https://upload.wikimedia.org/wikipedia/commons/" + digest[0] + "/" + digest[:2] + "/" + urllib.parse.quote(name)

def decode(path):
    data = subprocess.check_output(["ffmpeg","-v","error","-i",str(path),"-t","36","-vn","-ac","1","-ar",str(SR),"-f","f32le","-"],timeout=40)
    return np.frombuffer(data,dtype="<f4").copy()

def synthetic(kind):
    """Original matched environmental sound, only if a recording cannot be obtained.
    Chatter is never replaced by generic noise: unavailable speech stays silent."""
    rng = np.random.default_rng(sum(map(ord,kind))+193)
    n=SR*24
    t=np.arange(n)/SR
    noise=rng.normal(size=n)
    def band(low,high):
        f=np.fft.rfftfreq(n,1/SR)
        spec=np.fft.rfft(noise)
        weight=(1-np.exp(-(f/max(low,1))**2))*np.exp(-(f/high)**2)
        y=np.fft.irfft(spec*weight,n=n)
        return y/(np.std(y)+1e-8)
    def event(y,start,duration,frequency,decay=True):
        k=int(start*SR); length=min(int(duration*SR),n-k)
        if length<=0:return
        x=np.arange(length)/SR
        env=np.sin(np.pi*np.arange(length)/max(1,length-1))**2
        y[k:k+length]+=.28*env*np.sin(2*np.pi*(frequency*x+1300*x*x))
    if kind=="rain":return .55*band(200,6000)+.23*band(30,800)
    if kind=="thunder":return .35*band(200,5500)+.9*band(15,100)*(.2+.8*np.exp(-((t-9)/2)**2))
    if kind=="wind":return band(30,650)*(.5+.25*np.sin(2*np.pi*t/8))
    if kind=="ocean":return band(35,2000)*(.3+.7*(.5+.5*np.sin(2*np.pi*t/6))**2)
    if kind=="stream":return .7*band(400,4000)+.35*band(100,1200)
    if kind=="fire":
        y=.13*band(100,2000)
        for start in rng.uniform(0,23.8,180):
            k=int(start*SR);length=min(n-k,int(rng.uniform(.01,.09)*SR))
            y[k:k+length]+=rng.normal(size=length)*np.exp(-np.arange(length)/(SR*.012))*.5
        return y
    if kind in ("birds","forest","pond"):
        y=.07*band(80,1000)
        for start in rng.uniform(0,23,60 if kind=="pond" else 25):
            event(y,start,rng.uniform(.06,.27),rng.uniform(1900,4300) if kind!="pond" else rng.uniform(2800,4700))
        return y
    if kind=="city":
        y=.15*band(90,1200)
        for start in (3,9,16,21):y+=.6*band(30,450)*np.exp(-((t-start)/1.2)**2)
        return y
    if kind=="train":return .7*band(35,500)*(.75+.25*np.sin(2*np.pi*t*4))
    return None

def encode(samples,path):
    if len(samples)<SR*3 or not np.isfinite(samples).all():raise ValueError("Invalid or too short audio")
    samples=np.asarray(samples,dtype=np.float32)
    samples-=samples.mean()
    # Overlap tail into head so looping never cuts at a hard discontinuity.
    overlap=min(SR//2,len(samples)//8)
    mix=np.linspace(0,1,overlap,dtype=np.float32)
    head=samples[-overlap:]*(1-mix)+samples[:overlap]*mix
    samples=np.concatenate((head,samples[overlap:-overlap]))
    rms=float(np.sqrt(np.mean(samples*samples)))
    if rms<.0001:raise ValueError("Silent audio")
    samples=np.clip(samples*min(.13/rms,.85/(np.max(np.abs(samples))+1e-8)),-.85,.85)
    run(["ffmpeg","-v","error","-y","-f","f32le","-ar",str(SR),"-ac","1","-i","-","-codec:a","libmp3lame","-b:a","64k",str(path)],input=samples.astype("<f4").tobytes())
    if path.stat().st_size<4000:raise ValueError("Empty MP3")
    decoded=decode(path)
    if len(decoded)<SR*2 or not np.isfinite(decoded).all():raise ValueError("Cannot decode MP3")

def prepare(item):
    kind,name=item
    target=DEST/(kind+".mp3")
    original=True
    try:
        with tempfile.TemporaryDirectory() as tmp:
            raw=pathlib.Path(tmp)/"source"
            run(["curl","--fail","--location","--retry","1","--retry-delay","2","--connect-timeout","8","--max-time","25","--max-filesize","24000000","-A","Folio/1.27 (https://github.com/Cuby2000/Folio)","-o",str(raw),source_url(name)],stdout=subprocess.DEVNULL,stderr=subprocess.PIPE)
            encode(decode(raw),target)
    except Exception as e:
        print(f"{kind}: recording unavailable ({type(e).__name__}); checking matching local fallback",flush=True)
        original=False
        try:
            samples=synthetic(kind)
            if samples is None:raise ValueError("No matching local fallback")
            encode(samples,target)
        except Exception as fallback:
            target.unlink(missing_ok=True)
            print(f"{kind}: skipped ({fallback})",flush=True)
            return kind,None
    return kind,{"file":target.name,"source":"recording" if original else "original synthetic ambience","sha256":hashlib.sha256(target.read_bytes()).hexdigest(),"bytes":target.stat().st_size}

def build():
    DEST.mkdir(parents=True,exist_ok=True)
    for p in DEST.glob("*.mp3"):p.unlink()
    with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:
        catalog={k:v for k,v in pool.map(prepare,SOURCES.items()) if v}
    if not catalog:raise RuntimeError("No usable ambience assets")
    (DEST/"manifest.json").write_text(json.dumps(catalog,indent=2),encoding="utf-8")
    print(f"Bundled {len(catalog)} sound loops; {sum(v['bytes'] for v in catalog.values())/1e6:.2f} MB")

def check(apk):
    with zipfile.ZipFile(apk) as z:
        catalog=json.loads(z.read("assets/ambience/manifest.json"))
        assert len(catalog)>=9 and {"rain","birds","fire"}<=catalog.keys(), "Core ambience unavailable"
        for kind,v in catalog.items():
            assert kind in SOURCES and v["file"]==kind+".mp3"
            data=z.read("assets/ambience/"+v["file"])
            assert len(data)==v["bytes"] and hashlib.sha256(data).hexdigest()==v["sha256"]
        print("Verified bundled ambience:",", ".join(catalog))

if __name__=="__main__":
    if len(sys.argv)==3 and sys.argv[1]=="--check-apk":check(sys.argv[2])
    else:build()

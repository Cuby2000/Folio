"""Run after tools/voices.py with JDK 17, sherpa-onnx==1.13.8, numpy and soundfile.
Creates three PCM WAVs for blind review. Timing excludes model initialization."""
from pathlib import Path
import os, sys, subprocess, tempfile, zipfile, time, resource
import numpy as np
import soundfile as sf
import sherpa_onnx as s

base = Path(__file__).resolve().parents[1]
src = base / "app/src/main/java/app/folio"
assets = base / "app/src/main/assets/speech"
output = Path.cwd()
with tempfile.TemporaryDirectory() as tmp:
    os.chdir(tmp)
    with zipfile.ZipFile(assets / 'supertonic3.zip') as z:
        z.extractall()
    subprocess.run(['javac', '-encoding','UTF-8','-d','.',base/'tests/Probe.java',
                    *(src/(k+'.java') for k in ('Cast','SpanishSpeech','VoiceExpression','VoiceSmooth'))],check=True)
    probe = ['java','-cp','.','app.folio.Probe']
    rows = subprocess.check_output(probe,text=True).splitlines()
    model = s.OfflineTtsSupertonicModelConfig(
        **{k:k+'.int8.onnx' for k in ('duration_predictor','text_encoder','vector_estimator','vocoder')},
        tts_json='tts.json',unicode_indexer='unicode_indexer.bin',voice_style='voice.bin')
    tts = s.OfflineTts(s.OfflineTtsConfig(model=s.OfflineTtsModelConfig(num_threads=4,supertonic=model)))
    for row in rows:
        i,sid,pace,seed,mood,line = row.split('\t')
        g=s.GenerationConfig()
        g.extra={'lang':'es','seed':seed,'max_len':'360','silence_duration':'0.18'}
        g.num_steps=6
        g.sid=int(sid)
        g.speed=float(pace)
        t=time.monotonic()
        audio=tts.generate(line,g)
        dt=time.monotonic()-t
        x=np.array(audio.samples,dtype='float32')
        assert audio.sample_rate==44100 and np.isfinite(x).all() and x.size>4410
        x.tofile(i+".f32")
        print(row, "RTF",round(dt*44100/len(x),3),"peak RSS (Linux MiB)",resource.getrusage(0).ru_maxrss//1024,flush=True)
    subprocess.run(probe+['finish'],check=True,stdout=subprocess.DEVNULL)
    if "--demo" in sys.argv:
        folder=assets.parent/'demo'
        folder.mkdir(exist_ok=True)
        for i in range(3,len(rows)):
            (folder/f"{i-3}.pcm").write_bytes(Path(f"{i}.pcm").read_bytes())
    for name,indices in [('Quijote',range(2)),('Fecha',[2]),('Dialogo',range(3,len(rows)))]:
        samples=np.concatenate([np.fromfile(str(i)+'.pcm',dtype='<i2') for i in indices])
        assert np.abs(samples.astype(float)).max()<32767
        sf.write(output/(name+'.wav'),samples,44100,subtype="PCM_16")
    os.chdir(output)

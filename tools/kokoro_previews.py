"""Generate genuine offline Kokoro samples with the exact Android runtime version.
All examples are short original comparison passages. Do not download a voice model just to preview it.
"""
import argparse
import hashlib
import pathlib
import re
import subprocess
import tarfile
import zipfile

ROOT = pathlib.Path(__file__).resolve().parents[1]
JAVA = ROOT / 'app/src/main/java/app/folio/NaturalVoices.java'
IDS = list(map(int, re.search(r'IDS=\{([\d,\s]+)\}', JAVA.read_text()).group(1).replace('\n','').split(',')))
OUT = ROOT / 'app/src/main/assets/previews/kokoro'

def check_apk(path):
    with zipfile.ZipFile(path) as z:
        for sid in IDS:
            data = z.read(f'assets/previews/kokoro/{sid}.mp3')
            assert 1000 < len(data) < 500000, sid
            assert data.startswith(b'ID3') or data[0] == 255, sid
    print(f'APK contains {len(IDS)} Kokoro samples')

def group(sid):
    if sid < 20: return 'en-us'
    if sid < 28: return 'en'
    if sid in (28, 29, 53): return 'es'
    if sid == 30: return 'fr'
    if sid <= 34: return 'hi'
    if sid <= 36: return 'it'
    if sid <= 44: return 'pt-br'
    return 'zh'

TEXT = {
    'en-us': 'The morning was peaceful. She opened the window and smiled at the gentle breeze.',
    'en':    'The morning was peaceful. She opened the window and smiled at the gentle breeze.',
    'es':    'La mañana era tranquila. Abrió la ventana y sonrió al sentir la brisa suave.',
    'fr':    'Le matin était calme. Elle ouvrit la fenêtre et sourit à la douce brise.',
    'hi':    'सुबह बहुत शांत थी। उसने खिड़की खोली और हल्की हवा महसूस करके मुस्कराई।',
    'it':    'La mattina era tranquilla. Aprì la finestra e sorrise alla brezza leggera.',
    'pt-br': 'A manhã estava calma. Ela abriu a janela e sorriu ao sentir a brisa suave.',
    'zh':    '那是一个宁静的早晨。她打开窗户，感受着微风，露出了微笑。',
}

def generate(model_dir):
    import sherpa_onnx as s
    import numpy as np
    assert s.__version__ == '1.13.8', s.__version__
    assert (model_dir / 'model.int8.onnx').stat().st_size == 114202993
    assert (model_dir / 'voices.bin').stat().st_size == 54*510*256*4
    OUT.mkdir(parents=True, exist_ok=True)
    for lang in TEXT:
        speakers = [sid for sid in IDS if group(sid) == lang]
        if not speakers: continue
        kwargs = dict(model=str(model_dir/'model.int8.onnx'),voices=str(model_dir/'voices.bin'),
                      tokens=str(model_dir/'tokens.txt'),data_dir=str(model_dir/'espeak-ng-data'),lang=lang)
        fsts = ''
        if lang == 'zh':
            kwargs.update(lang='',lexicon=','.join(str(model_dir/x) for x in ['lexicon-us-en.txt','lexicon-zh.txt']))
            fsts = ','.join(str(model_dir/x) for x in ['date-zh.fst','phone-zh.fst','number-zh.fst'])
        tts = s.OfflineTts(s.OfflineTtsConfig(model=s.OfflineTtsModelConfig(kokoro=s.OfflineTtsKokoroModelConfig(**kwargs),num_threads=3),rule_fsts=fsts))
        for sid in speakers:
            a = tts.generate(TEXT[lang], sid=sid, speed=1.0)
            pcm = np.asarray(a.samples)
            assert a.sample_rate >= 8000 and .5 < len(pcm)/a.sample_rate < 30 and np.isfinite(pcm).all() and np.abs(pcm).max() > .01, (lang,sid)
            data = (np.clip(pcm,-1,1)*32767).astype('<i2').tobytes()
            dst = OUT / f'{sid}.mp3'
            subprocess.run(['ffmpeg','-hide_banner','-loglevel','error','-y','-f','s16le','-ar',str(a.sample_rate),'-ac','1','-i','pipe:0','-codec:a','libmp3lame','-b:a','48k',str(dst)],input=data,check=True)
            assert dst.stat().st_size > 1000
            print(f'{lang} {sid}: {len(pcm)/a.sample_rate:.2f}s, {dst.stat().st_size} bytes',flush=True)
        del tts
    assert {int(p.stem) for p in OUT.glob('*.mp3')} == set(IDS)
    print(f'Generated {len(IDS)} verified samples for {len(TEXT)} language/region groups.')

if __name__ == '__main__':
    parser=argparse.ArgumentParser()
    parser.add_argument('--model-dir',type=pathlib.Path)
    parser.add_argument('--check-apk',type=pathlib.Path)
    args=parser.parse_args()
    if args.check_apk: check_apk(args.check_apk)
    else:
        model=args.model_dir
        if model is None:
            archive=ROOT/'build/speech/kok.tar.bz2'
            assert hashlib.sha256(archive.read_bytes()).hexdigest()=='72c347230107ef8a31098ec4d468a605244beef5f1ed00db97efa13518800653'
            target=ROOT/'build/speech/kokoro-preview'
            target.mkdir(exist_ok=True)
            with tarfile.open(archive,'r:bz2') as tar: tar.extractall(target,filter='data')
            model=target/'kokoro-int8-multi-lang-v1_0'
        generate(model)

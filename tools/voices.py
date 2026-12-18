"""Prepare the pinned arm64 Android runtime and multilingual Kokoro v1 voices."""
import hashlib, pathlib, subprocess, sys, tarfile, shutil, zipfile
root=pathlib.Path(__file__).resolve().parents[1]
cache=pathlib.Path(sys.argv[1] if len(sys.argv)>1 else root/'build'/'speech')
cache.mkdir(parents=True,exist_ok=True)
def get(url,filename,digest):
    dest=cache/filename
    if not dest.exists():
        subprocess.run(['curl','-fLsS','--retry','2','https://github.com/k2-fsa/sherpa-onnx/releases/download/'+url,'-o',dest],check=True)
    assert hashlib.sha256(dest.read_bytes()).hexdigest()==digest,filename
    return dest
aar=get('v2.0.1/sherpa-onnx-static-link-onnxruntime-2.0.1.aar','sherpa-2.0.1.aar','07e042d97f3a6bd5b7fe74d4eef0513dc01a714b16c15a903250095aba43a575')
archive=get('tts-models/kokoro-int8-multi-lang-v1_0.tar.bz2','kok.tar.bz2','72c347230107ef8a31098ec4d468a605244beef5f1ed00db97efa13518800653')
libs=root/'app/libs'
libs.mkdir(exist_ok=True)
shutil.copyfile(aar,libs/'sherpa.aar')
out=root/'app/src/main/assets/speech'
out.mkdir(parents=True,exist_ok=True)
with tarfile.open(archive,'r|bz2') as src,zipfile.ZipFile(out/'english.zip','w',zipfile.ZIP_DEFLATED) as z:
    for item in src:
        if not item.isfile():continue
        name=item.name.split('/',1)[1]
        if name=='voices.bin':
            stride=510*256*4
            data=src.extractfile(item).read()
            assert len(data)==stride*54
            selected=bytearray(len(data))
            for i in range(54):
                selected[i*stride:(i+1)*stride]=data[i*stride:(i+1)*stride]
            z.writestr(name,selected)
        elif name=='tokens.txt' or name.startswith('espeak-ng-data/'):
            z.writestr(name,src.extractfile(item).read())

# Bundle the complete verified model once; no separate English/Spanish download.
supertonic=get('tts-models/sherpa-onnx-supertonic-3-tts-int8-2026-05-11.tar.bz2','supertonic3.tar.bz2','82fa96f91c4ef8abaae3a14a3f4153facf88bed821d1f7331cec2700f432c427')
required={'duration_predictor.int8.onnx','text_encoder.int8.onnx','vector_estimator.int8.onnx','vocoder.int8.onnx','tts.json','unicode_indexer.bin','voice.bin'}
seen=set()
with tarfile.open(supertonic,'r:bz2') as src,zipfile.ZipFile(out/'supertonic3.zip','w',zipfile.ZIP_STORED) as z:
    for item in src:
        if not item.isfile():continue
        name=pathlib.PurePosixPath(item.name).name
        if name in required:
            assert name not in seen and item.size>0,name
            seen.add(name)
            with src.extractfile(item) as inp,z.open(name,'w') as dst:
                shutil.copyfileobj(inp,dst)
        elif name.lower().startswith(('license','notice','readme')):
            if name not in z.namelist():z.writestr(name,src.extractfile(item).read())
assert seen==required,required-seen

# Keep the original English int8 engine. Spanish uses unquantized upstream ONNX weights.
fp32_hashes={
    'duration_predictor.onnx':'c3eb91414d5ff8a7a239b7fe9e34e7e2bf8a8140d8375ffb14718b1c639325db',
    'text_encoder.onnx':'c7befd5ea8c3119769e8a6c1486c4edc6a3bc8365c67621c881bbb774b9902ff',
    'vector_estimator.onnx':'883ac868ea0275ef0e991524dc64f16b3c0376efd7c320af6b53f5b780d7c61c',
    'vocoder.onnx':'085de76dd8e8d5836d6ca66826601f615939218f90e519f70ee8a36ed2a4c4ba',
}
with zipfile.ZipFile(out/'supertonic3-es-studio.zip','w',zipfile.ZIP_STORED) as z:
    for name,digest in fp32_hashes.items():
        dest=cache/('supertonic3-fp32-'+name)
        if not dest.exists():
            tmp=dest.with_suffix('.part')
            subprocess.run(['curl','-fLsS','--retry','3','https://huggingface.co/Supertone/supertonic-3/resolve/724fb5a/onnx/'+name,'-o',str(tmp)],check=True)
            tmp.replace(dest)
        with dest.open('rb') as inp:
            assert hashlib.file_digest(inp,'sha256').hexdigest()==digest,name
        z.write(dest,name)
    # Reuse verified matching speaker style, configuration and converted index.
    with zipfile.ZipFile(out/'supertonic3.zip') as common:
        for name in ('tts.json','unicode_indexer.bin','voice.bin'):
            z.writestr(name,common.read(name))
        for name in common.namelist():
            if name.lower().startswith(('license','notice','readme')):
                z.writestr(name,common.read(name))

# Native Spanish Pocket TTS checkpoint and upstream's packaged Lola voice.
# Pin the export revision and verify the archive SHA-256 published by Hugging Face.
pocket=cache/'pocket-spanish-d92afeb.tar.bz2'
if not pocket.exists():
    temp=pocket.with_suffix('.part')
    subprocess.run(['curl','-fLsS','--retry','3','https://huggingface.co/Duf-1/pocket-tts-sherpa-onnx/resolve/d92afeb/pocket-spanish-int8.tar.bz2','-o',str(temp)],check=True)
    temp.replace(pocket)
with pocket.open('rb') as inp:
    assert hashlib.file_digest(inp,'sha256').hexdigest()=='06bba2e2855f806b460ec69179ae02e76fc1a3f381a2d944eeed34e5dce388c1'
required={'lm_flow.int8.onnx','lm_main.int8.onnx','encoder.onnx','decoder.onnx','text_conditioner.onnx','vocab.json','token_scores.json','lola.wav'}
seen=set()
with tarfile.open(pocket,'r:bz2') as src,zipfile.ZipFile(out/'pocket-es.zip','w',zipfile.ZIP_STORED) as z:
    for item in src:
        if not item.isfile():continue
        name=pathlib.PurePosixPath(item.name).name
        if name in required:
            assert name not in seen and item.size>0,name
            seen.add(name)
            with src.extractfile(item) as inp,z.open(name,'w') as dst:
                shutil.copyfileobj(inp,dst)
    z.writestr('NOTICE.txt','Pocket TTS by Kyutai, CC BY 4.0 https://creativecommons.org/licenses/by/4.0/ . ONNX export by Duf-1, https://huggingface.co/Duf-1/pocket-tts-sherpa-onnx (revision d92afeb). Lola is the Spanish example voice supplied by the exporter, sourced from Mozilla Common Voice (CC0), as documented in its model card. For synthetic audiobook narration only; do not impersonate speakers.')
assert seen==required,required-seen

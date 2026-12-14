"""Prepare the arm64 Android runtime and the English subset of Kokoro v1."""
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
aar=get('v1.12.29/sherpa-onnx-static-link-onnxruntime-1.12.29.aar','sherpa.aar','b01b05ab9b7f36759bf1906bfac70167d33c56998668e9f7d6fccf86a2022094')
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
        if name=='model.int8.onnx':
            with open(out/'model.xz','wb') as f:
                subprocess.run(['xz','-6','-T2','-c'],input=src.extractfile(item).read(),stdout=f,check=True)
        elif name=='voices.bin':
            stride=510*256*4
            data=src.extractfile(item).read()
            assert len(data)==stride*54
            selected=bytearray(len(data))
            for i in (3,2,16,14,21,22,26,24):
                selected[i*stride:(i+1)*stride]=data[i*stride:(i+1)*stride]
            z.writestr(name,selected)
        elif name in ['tokens.txt','espeak-ng-data/en_dict'] or (name.startswith('espeak-ng-data/') and not name.endswith('_dict')):
            z.writestr(name,src.extractfile(item).read())

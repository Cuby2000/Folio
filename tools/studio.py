"""Cross-compile the optional Qwen runtime with the installed Android NDK."""
from pathlib import Path
import os, subprocess, shutil
root=Path(__file__).resolve().parents[1]
build=root/'build/studio'
src=build/'speech'
build.mkdir(exist_ok=True,parents=True)
def run(*args):subprocess.run(args,check=True)
revision='0a21657ca8e9f21a02d1063ef091b5254c06e9a5'
if not (src/'.git').exists():
    run('git','init',src)
run('git','-C',src,'fetch','--depth=1','https://github.com/nyosegawa/speech.cpp.git',revision)
run('git','-C',src,'checkout','--detach',revision)
run('git','-C',src,'submodule','update','--init','--depth','1')
ndk=Path(os.environ.get('ANDROID_NDK_HOME') or os.environ['ANDROID_NDK_ROOT'])
run('cmake','-S',root/'app/src/main/cpp','-B',build,'-G','Ninja',
    '-DSPEECH_SOURCE='+str(src),'-DCMAKE_TOOLCHAIN_FILE='+str(ndk/'build/cmake/android.toolchain.cmake'),
    '-DANDROID_ABI=arm64-v8a','-DANDROID_PLATFORM=android-26','-DANDROID_STL=c++_static','-DCMAKE_BUILD_TYPE=Release')
run('cmake','--build',build,'--target','director','-j','3')
dest=root/'app/src/main/jniLibs/arm64-v8a'
dest.mkdir(parents=True,exist_ok=True)
shutil.copyfile(build/'libdirector.so',dest/'libdirector.so')

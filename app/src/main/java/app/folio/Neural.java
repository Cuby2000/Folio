package app.folio;

import android.content.Context;
import android.media.*;
import android.os.Handler;
import com.k2fsa.sherpa.onnx.*;
import java.io.*;
import java.util.concurrent.*;
import java.util.zip.*;
import org.tukaani.xz.XZInputStream;

/** All native synthesis, including disposal, is serialized off the main thread. */
final class Neural {
    static final int[] IDS={3,16,21,26,2,14,22,24};
    static final String[] NAMES={"Heart","Michael","Emma","George","Bella","Fenrir","Isabella","Daniel"};
    static String name(int id){
        for(int i=0;i<IDS.length;i++)if(id==IDS[i])return NAMES[i];
        for(int i=0;i<VoicePacks.IDS.length;i++)if(id==VoicePacks.IDS[i])return VoicePacks.NAMES[i];
        return "Phone";
    }
    private static final ExecutorService queue=Executors.newSingleThreadExecutor();
    private final Handler main;
    private final Context context;
    private volatile int generation;
    private OfflineTts model;
    private String accent;
    private String cacheKey;
    private short[] cache;
    private AudioTrack track;
    boolean waiting;

    Neural(Context c,Handler h){context=c.getApplicationContext();main=h;}
    private static void copy(InputStream in,File file) throws IOException {
        try(FileOutputStream out=new FileOutputStream(file)){
            byte[] buffer=new byte[65536];
            for(int n;(n=in.read(buffer))!=-1;)out.write(buffer,0,n);
        }
    }
    private File install() throws IOException {
        File dir=installEnglish();
        File flag=new File(dir,"piper-v1");
        if(!flag.isFile()){
            for(String name:new String[]{"es_dict","ro_dict","100.txt","102.txt","103.txt"}){
                File target=name.endsWith("_dict")?new File(dir,"espeak-ng-data/"+name):new File(dir,name);
                try(InputStream in=context.getAssets().open("piper/"+name)){copy(in,target);}
            }
            flag.createNewFile();
        }
        return dir;
    }
    private File installEnglish() throws IOException {
        File dir=new File(context.getNoBackupFilesDir(),"kokoro-v1-en8");
        File flag=new File(dir,"ready");
        if(flag.isFile())return dir;
        if(!dir.isDirectory() && !dir.mkdirs())throw new IOException();
        try(InputStream in=new XZInputStream(context.getAssets().open("speech/model.xz"),32768)){
            copy(in,new File(dir,"model.int8.onnx"));
        }
        try(ZipInputStream zip=new ZipInputStream(context.getAssets().open("speech/english.zip"))){
            for(ZipEntry e;(e=zip.getNextEntry())!=null;){
                File dest=new File(dir,e.getName());
                if(!dest.getCanonicalPath().startsWith(dir.getCanonicalPath()+File.separator))throw new IOException();
                File parent=dest.getParentFile();
                if(!parent.isDirectory() && !parent.mkdirs())throw new IOException();
                copy(zip,dest);
            }
        }
        flag.createNewFile();
        return dir;
    }
    static OfflineTts create(File dir,String language){
        String root=dir.getAbsolutePath()+File.separator;
        OfflineTtsConfig config=new OfflineTtsConfig();
        config.getModel().setNumThreads(3);
        OfflineTtsKokoroModelConfig k=config.getModel().getKokoro();
        k.setModel(root+"model.int8.onnx");
        k.setVoices(root+"voices.bin");
        k.setTokens(root+"tokens.txt");
        k.setDataDir(root+"espeak-ng-data");
        k.setLang(language);
        return new OfflineTts(null,config);
    }
    private void load(int id) throws IOException {
        String language=id>=100?"piper"+VoicePacks.pack(id):id>=20?"en":"en-us";
        if(model!=null && language.equals(accent))return;
        unload();
        File models=context.getNoBackupFilesDir();
        if(!VoicePacks.installed(models,id))throw new IOException("Voice unavailable");
        model=id>=100?VoicePacks.create(install(),models,id):create(install(),language);
        accent=language;
    }
    private void unload(){
        if(model!=null)model.release();
        model=null;cache=null;cacheKey=null;
    }
    void warm(int id){
        int request=generation;
        queue.execute(()->{
            if(request!=generation)return;
            try{load(id);}catch(Exception|LinkageError ignored){/* Retry on play. */}
        });
    }
    private short[] render(String text,int id,float speed)throws IOException{
        String key=id+"/"+speed+"/"+text;
        if(key.equals(cacheKey))return cache;
        load(id);
        float[] raw=model.generate(text,VoicePacks.speaker(id),speed).getSamples();
        // A punctuation-only section may have no audio.
        short[] pcm=new short[Math.max(4800,raw.length)];
        for(int i=0;i<raw.length;i++)pcm[i]=(short)(32767*Math.max(-1f,Math.min(1f,raw[i])));
        cacheKey=key;cache=pcm;
        return pcm;
    }
    void stop(){
        generation++;waiting=false;
        if(track!=null){track.release();track=null;}
    }
    void close(){stop();queue.execute(this::unload);}
    void speak(String text,String next,int id,float speed,Runnable started,Runnable done,Runnable failed){
        stop();
        waiting=true;
        int request=generation;
        queue.execute(()->{
            if(request!=generation)return;
            try{
                short[] pcm=render(text,id,speed);
                int hz=model.sampleRate();
                if(request!=generation)return;
                main.post(()->{
                    if(request!=generation)return;
                    waiting=false;
                    try{
                        track=new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                            .setAudioFormat(new AudioFormat.Builder().setSampleRate(hz)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(pcm.length*2).build();
                        if(track.write(pcm,0,pcm.length)!=pcm.length)throw new IllegalStateException();
                        track.play();started.run();
                        main.postDelayed(new Runnable(){
                            public void run(){
                                if(request!=generation)return;
                                int left=pcm.length-track.getPlaybackHeadPosition();
                                if(left<=0){done.run();return;}
                                main.postDelayed(this,Math.min(100,Math.max(15,(int)(left*1000L/hz))));
                            }
                        },pcm.length*1000L/hz);
                    }catch(RuntimeException e){failed.run();}
                });
                // Generate one sentence ahead while the current audio is playing.
                if(next!=null && request==generation){
                    try{render(next,id,speed);}catch(Exception ignored){}
                }
            }catch(Exception|LinkageError e){main.post(()->{if(request==generation)failed.run();});}
        });
    }
}

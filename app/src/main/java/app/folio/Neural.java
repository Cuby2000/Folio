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
        return id>=10000?Catalog.of(id).title(id):"Phone";
    }
    // Folio 1.9 accidentally reversed the Sharvard display names. Keep the old
    // storage keys so that cached audio remains bound to its original speaker.
    static String storageName(int id){return id==100?"Luna":id==101?"Sol":name(id);}
    static String displayRecordingName(String stored){return "Luna".equals(stored)?"Sol":"Sol".equals(stored)?"Luna":stored;}
    private static final ExecutorService queue=Executors.newSingleThreadExecutor();
    private final Handler main;
    private final Context context;
    private volatile int generation;
    private OfflineTts model;
    private String accent;
    private String cacheKey;
    private Recording.Clip cache;
    private AudioTrack track;
    private SpeechClient speech;
    boolean waiting;
    volatile String lastFailure="";
    void recordFailure(Throwable e){String m=e.getMessage();lastFailure=e.getClass().getSimpleName()+(m==null?"":": "+m.substring(0,Math.min(200,m.length())));android.util.Log.e("FolioSpeech",lastFailure,e);}

    Neural(Context c,Handler h){context=c.getApplicationContext();main=h;}
    private static void copy(InputStream in,File file) throws IOException {
        try(FileOutputStream out=new FileOutputStream(file)){
            byte[] buffer=new byte[65536];
            for(int n;(n=in.read(buffer))!=-1;)out.write(buffer,0,n);
        }
    }
    static boolean assetsReady(Context c,int id){
        if(id<0)return false;
        File root=c.getNoBackupFilesDir(),data=new File(root,"kokoro-v1-en8");
        if(!VoicePacks.installed(root,id)||new File(data,"espeak-ng-data/phontab").length()==0)return false;
        if(id<100)return new File(data,"model.int8.onnx").length()==114202993&&new File(data,"voices.bin").length()>0&&new File(data,"tokens.txt").length()>0;
        return new File(data,VoicePacks.pack(id)+".txt").length()>0&&(id>=10000?new File(data,"dictionaries-v1").isFile():new File(data,"espeak-ng-data/"+(id==103?"ro_dict":"es_dict")).length()>0);
    }
    static synchronized File prepareFiles(Context context,int id) throws IOException {
        // The downloader and isolated speech service share these files. Serialize preparation across processes.
        File lock=new File(context.getNoBackupFilesDir(),"speech-assets.lock");
        try(RandomAccessFile access=new RandomAccessFile(lock,"rw");java.nio.channels.FileLock ignored=access.getChannel().lock()){
            return prepareLocked(context,id);
        }
    }
    private static File prepareLocked(Context context,int id)throws IOException {
        File dir=installVocabulary(context);
        if(id<100){
            File model=new File(dir,"model.int8.onnx");
            if(model.length()!=114202993){
                File archive=VoicePacks.file(context.getNoBackupFilesDir(),id);
                File temp=new File(dir,"unpacking.tmp");
                try(InputStream in=new XZInputStream(new FileInputStream(archive),32768)){
                    copy(in,temp);
                    if(temp.length()!=114202993 || !temp.renameTo(model))throw new IOException("Model unpack failed");
                }finally{temp.delete();}
                archive.delete();
            }
        }
        File flag=new File(dir,"piper-v1");
        if(!flag.isFile()||new File(dir,"100.txt").length()==0||new File(dir,"102.txt").length()==0||new File(dir,"103.txt").length()==0){
            for(String name:new String[]{"es_dict","ro_dict","100.txt","102.txt","103.txt"}){
                File target=name.endsWith("_dict")?new File(dir,"espeak-ng-data/"+name):new File(dir,name);
                try(InputStream in=context.getAssets().open("piper/"+name)){copy(in,target);}
            }
            flag.createNewFile();
        }
        if(id>=10000){
            File ready=new File(dir,"dictionaries-v1");
            if(!ready.exists()){
                try(ZipInputStream zip=new ZipInputStream(context.getAssets().open("dictionaries.zip"))){
                    for(ZipEntry entry;(entry=zip.getNextEntry())!=null;){
                        if(!entry.getName().matches("[a-zA-Z0-9_-]+_dict"))throw new IOException();
                        copy(zip,new File(dir,"espeak-ng-data/"+entry.getName()));
                    }
                }
                ready.createNewFile();
            }
            File tokens=new File(dir,VoicePacks.pack(id)+".txt");
            if(tokens.length()==0)try(InputStream in=context.getAssets().open("phonemes/"+Catalog.of(id).tokens)){
                File temp=new File(dir,"tokens.tmp");
                copy(in,temp);
                if(!temp.renameTo(tokens))throw new IOException("Cannot install voice vocabulary");
            }
        }
        return dir;
    }
    private static File installVocabulary(Context context) throws IOException {
        File dir=new File(context.getNoBackupFilesDir(),"kokoro-v1-en8");
        File flag=new File(dir,"ready");
        if(flag.isFile()&&new File(dir,"voices.bin").length()>0&&new File(dir,"tokens.txt").length()>0&&new File(dir,"espeak-ng-data/phontab").length()>0)return dir;
        if(!dir.isDirectory() && !dir.mkdirs())throw new IOException();
        try(ZipInputStream zip=new ZipInputStream(context.getAssets().open("speech/english.zip"))){
            for(ZipEntry e;(e=zip.getNextEntry())!=null;){
                File dest=new File(dir,e.getName());
                if(!dest.getCanonicalPath().startsWith(dir.getCanonicalPath()+File.separator))throw new IOException();
                if(e.isDirectory()){if(!dest.isDirectory()&&!dest.mkdirs())throw new IOException("Cannot prepare speech directory");continue;}
                File parent=dest.getParentFile();
                if(!parent.isDirectory() && !parent.mkdirs())throw new IOException();
                copy(zip,dest);
            }
        }
        if(new File(dir,"voices.bin").length()==0||new File(dir,"tokens.txt").length()==0||new File(dir,"espeak-ng-data/phontab").length()==0)throw new IOException("Required speech vocabulary missing from installer");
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
        File data=prepareFiles(context,id);
        model=id>=100?VoicePacks.create(data,models,id):create(data,language);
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
            // No native initialization on book open; preparation is optional and off the UI thread.
            if(VoicePacks.installed(context.getNoBackupFilesDir(),id))try{prepareFiles(context,id);}catch(Exception e){recordFailure(e);}
        });
    }
    void check(int id,String sample,java.util.function.Consumer<String> result){
        queue.execute(()->{
            String status;
            try{render(sample,id,1f);status="Speech engine successfully generated audio for "+name(id);}
            catch(Exception|LinkageError|OutOfMemoryError e){recordFailure(e);status="Voice test failed: "+lastFailure;}
            String finalStatus=status;main.post(()->result.accept(finalStatus));
        });
    }
    private Recording.Clip render(String text,int id,float speed)throws IOException{
        String key=id+"/"+speed+"/"+text;
        if(key.equals(cacheKey)&&cache!=null)return cache;
        if(speech==null)speech=new SpeechClient(context);
        Recording.Clip result=speech.render(text,id,speed);
        cacheKey=key;cache=result;lastFailure="";return result;
    }
    // Called only inside the dedicated :speech service process.
    Recording.Clip renderLocal(String text,int id,float speed)throws IOException{
        String key=id+"/"+speed+"/"+text;
        if(key.equals(cacheKey)&&cache!=null)return cache;
        load(id);
        GeneratedAudio audio=model.generate(text,VoicePacks.speaker(id),speed);
        if(audio==null)throw new IOException("Speech engine returned no audio");
        float[] raw=audio.getSamples();
        if(raw==null||raw.length==0||audio.getSampleRate()<=0)throw new IOException("Speech engine returned empty audio for "+name(id));
        lastFailure="";
        short[] pcm=new short[Math.max(4800,raw.length)];
        for(int i=0;i<raw.length;i++)pcm[i]=(short)(32767*Math.max(-1f,Math.min(1f,raw[i])));
        cacheKey=key;cache=new Recording.Clip(pcm,audio.getSampleRate());
        return cache;
    }
    private Recording.Clip renderCast(java.util.List<Cast.Part> parts,float speed)throws IOException{
        final int rate=24000;
        java.util.ArrayList<short[]> chunks=new java.util.ArrayList<>();
        int total=0;
        for(Cast.Part part:parts){
            Recording.Clip clip=render(part.text,part.voice,speed*part.pace/part.pitch);
            double step=clip.rate*(double)part.pitch/rate;
            int count=Math.max(1,(int)Math.ceil(clip.pcm.length/step));
            short[] resampled=new short[count];
            for(int j=0;j<count;j++){
                double x=Math.min(clip.pcm.length-1,j*step);
                int a=(int)x,b=Math.min(clip.pcm.length-1,a+1);
                resampled[j]=(short)(clip.pcm[a]+(clip.pcm[b]-clip.pcm[a])*(x-a));
            }
            chunks.add(resampled);total+=count;
        }
        short[] result=new short[Math.max(4800,total)];
        int offset=0;
        for(short[] chunk:chunks){System.arraycopy(chunk,0,result,offset,chunk.length);offset+=chunk.length;}
        return new Recording.Clip(result,rate);
    }
    Future<?> generateCast(Recording recording,int index,java.util.List<Cast.Part> parts,float speed){
        long ticket=Recording.epoch;
        return queue.submit(()->{
            if(!recording.part(index).exists())recording.save(index,renderCast(parts,speed),ticket);
            return null;
        });
    }
    private Recording.Clip obtainCast(Recording recording,int index,java.util.List<Cast.Part> parts,float speed,long ticket,Runnable warning)throws IOException{
        if(recording==null)return renderCast(parts,speed);
        Recording.Clip clip=recording.read(index);
        if(clip!=null)return clip;
        clip=renderCast(parts,speed);
        try{recording.save(index,clip,ticket);}catch(IOException ex){main.post(warning);}
        return clip;
    }
    void speakCast(Recording recording,int index,java.util.List<Cast.Part> parts,java.util.List<Cast.Part> next,float speed,
                   Runnable started,Runnable done,Runnable failed,Runnable warning){
        speakInternal(recording,index,false,null,null,0,speed,parts,next,started,done,failed,warning);
    }
    Future<?> generate(Recording recording,int index,String text,int id,float speed){
        long ticket=Recording.epoch;
        return queue.submit(()->{
            if(!recording.part(index).exists())recording.save(index,render(text,id,speed),ticket);
            return null;
        });
    }
    private Recording.Clip obtain(Recording recording,int index,String text,int id,float speed,
                                  boolean archived,long ticket,Runnable warning)throws IOException{
        if(recording==null)return render(text,id,speed);
        Recording.Clip clip=recording.read(index);
        if(clip!=null)return clip;
        if(archived)throw new IOException("Recording unavailable");
        clip=render(text,id,speed);
        try{recording.save(index,clip,ticket);}catch(IOException ex){main.post(warning);}
        return clip;
    }
    void stop(){
        generation++;waiting=false;
        if(track!=null){track.release();track=null;}
    }
    void close(){stop();queue.execute(()->{if(speech!=null){speech.close();speech=null;}unload();});}
    void closeLocal(){unload();}
    void speak(Recording recording,int index,boolean archived,String text,String next,int id,float speed,
               Runnable started,Runnable done,Runnable failed,Runnable warning){
        speakInternal(recording,index,archived,text,next,id,speed,null,null,started,done,failed,warning);
    }
    private void speakInternal(Recording recording,int index,boolean archived,String text,String next,int id,float speed,
               java.util.List<Cast.Part> parts,java.util.List<Cast.Part> nextParts,
               Runnable started,Runnable done,Runnable failed,Runnable warning){
        long ticket=Recording.epoch;
        stop();
        waiting=true;
        int request=generation;
        queue.execute(()->{
            if(request!=generation)return;
            try{
                Recording.Clip audio=parts==null?obtain(recording,index,text,id,speed,archived,ticket,warning):obtainCast(recording,index,parts,speed,ticket,warning);
                short[] pcm=audio.pcm;
                int hz=audio.rate;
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
                    }catch(RuntimeException e){recordFailure(e);failed.run();}
                });
                // Generate one sentence ahead while the current audio is playing.
                if((next!=null||nextParts!=null) && request==generation){
                    try{if(nextParts!=null)obtainCast(recording,index+1,nextParts,speed,ticket,warning);else obtain(recording,index+1,next,id,speed,false,ticket,warning);}catch(Exception ignored){}
                }
            }catch(Exception|LinkageError|OutOfMemoryError e){recordFailure(e);main.post(()->{if(request==generation){waiting=false;failed.run();}});}
        });
    }
}

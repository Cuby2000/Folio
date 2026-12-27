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
        if(QwenVoices.is(id))return QwenVoices.name(id);
        if(id==230)return "Lola · Pocket Spanish";
        if(PremiumVoice.is(id))return PremiumVoice.name(id);
        String natural=NaturalVoices.name(id);if(natural!=null)return natural;
        for(int i=0;i<VoicePacks.IDS.length;i++)if(id==VoicePacks.IDS[i])return VoicePacks.NAMES[i];
        return id>=10000?Catalog.of(id).title(id):"Phone";
    }
    private static final ExecutorService queue=Executors.newSingleThreadExecutor();
    private final Handler main;
    private final Context context;
    private volatile int generation;
    private OfflineTts model;
    private String accent;
    private String cacheKey;
    private Recording.Clip cache;
    private AudioTrack track;
    boolean waiting;

    Neural(Context c,Handler h){context=c.getApplicationContext();main=h;}
    private static void copy(InputStream in,File file) throws IOException {
        try(FileOutputStream out=new FileOutputStream(file)){
            byte[] buffer=new byte[65536];
            for(int n;(n=in.read(buffer))!=-1;)out.write(buffer,0,n);
        }
    }
    private File install(int id) throws IOException {
        File dir=installVocabulary();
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
        if(!flag.isFile()){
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
            if(!tokens.exists())try(InputStream in=context.getAssets().open("phonemes/"+Catalog.of(id).tokens)){
                File temp=new File(dir,"tokens.tmp");
                copy(in,temp);
                if(!temp.renameTo(tokens))throw new IOException("Cannot install voice vocabulary");
            }
        }
        return dir;
    }
    private File installVocabulary() throws IOException {
        File dir=new File(context.getNoBackupFilesDir(),"kokoro-v1-en8");
        File flag=new File(dir,"ready-voices-v2");
        if(flag.isFile())return dir;
        if(!dir.isDirectory() && !dir.mkdirs())throw new IOException();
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
        if(QwenVoices.is(id)){
            if(model!=null)unload();
            return;
        }
        String language=id==230?"pocket-es-d92afeb":PremiumVoice.is(id)?"supertonic3":id>=100?"piper"+VoicePacks.pack(id):NaturalVoices.phonemeLanguage(id);
        if(model!=null && language.equals(accent))return;
        unload();
        File models=context.getNoBackupFilesDir();
        if(!VoicePacks.installed(models,id))throw new IOException("Voice unavailable");
        model=id==230?PocketSpanish.create(context):PremiumVoice.is(id)?PremiumVoice.create(context,id):id>=100?VoicePacks.create(install(id),models,id):create(install(id),language);
        accent=language;
    }
    private void unload(){
        Studio.close();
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
    private int smoothing(Recording recording){
        int setting=context.getSharedPreferences("state",0).getInt("spanish.smoothing",2);
        int expression=context.getSharedPreferences("state",0).getInt("spanish.expression",2);
        int smooth=recording==null?VoiceSmooth.clamp(setting):VoiceSmooth.fromRecording(recording.voice,setting);
        int expressive=recording==null?VoiceExpression.clamp(expression):VoiceExpression.fromRecording(recording.voice,expression);
        return smooth+4*expressive;
    }
    static boolean spanish(int id){
        if(id<0)return false;
        if(QwenVoices.is(id))return QwenVoices.language(id).equals("es");
        if(id==230||PremiumVoice.studio(id)||id==100||id==101||id==102)return true;
        if(id<100)return "es".equals(NaturalVoices.language(id));
        return id>=10000&&"es".equals(Catalog.of(id).locale.getLanguage());
    }
    private Recording.Clip render(String text,int id,float speed,int smoothing)throws IOException{
        return render(text,id,speed,smoothing,"");
    }
    private Recording.Clip render(String text,int id,float speed,int smoothing,String delivery)throws IOException{
        String key=id+"/"+speed+"/"+smoothing+"/"+text+"\u0000"+delivery;
        if(key.equals(cacheKey))return cache;
        load(id);
        boolean es=spanish(id);
        int expression=smoothing/4;
        float pace=es?VoiceExpression.pace(text,delivery,speed,expression):speed;
        String spoken=es?SpanishSpeech.prepare(text):text;
        float[] raw;
        int sampleRate;
        if(QwenVoices.is(id)){
            raw=Studio.generate(context,id,spoken,pace);
            sampleRate=24000;
        }else{
            GeneratedAudio audio=id==230?PocketSpanish.generate(context,model,text,pace):PremiumVoice.is(id)?PremiumVoice.generate(model,text,id,pace):model.generate(spoken,VoicePacks.speaker(id),pace);
            raw=audio.getSamples();
            sampleRate=audio.getSampleRate();
        }
        if(raw==null||raw.length==0||sampleRate<8000)throw new IOException("Voice returned no audio");
        for(float sample:raw)if(!Float.isFinite(sample))throw new IOException("Voice returned invalid audio");
        short[] pcm;
        if(es){
            float[] cleaned=VoiceSmooth.process(raw,sampleRate,smoothing%4);
            float[] shaped=VoiceExpression.process(cleaned,sampleRate,text,delivery,expression);
            pcm=SpanishSpeech.finish(shaped,sampleRate,text,speed);
            // Retain intentional quiet delivery after whole-utterance level matching.
            if(expression>0&&VoiceExpression.delivery(text,delivery)==VoiceExpression.Mood.SOFT){
                float gain=expression==1?.91f:.79f;
                for(int i=0;i<pcm.length;i++)pcm[i]=(short)Math.round(pcm[i]*gain);
            }
        }
        else{
            pcm=new short[Math.max(4800,raw.length)];
            for(int i=0;i<raw.length;i++)pcm[i]=(short)(32767*Math.max(-1f,Math.min(1f,raw[i])));
        }
        cacheKey=key;cache=new Recording.Clip(pcm,sampleRate);
        return cache;
    }
    private Recording.Clip renderCast(java.util.List<Cast.Part> parts,float speed,int smoothing)throws IOException{
        final int rate=parts.stream().anyMatch(part->PremiumVoice.studio(part.voice))?44100:24000;
        java.util.ArrayList<short[]> chunks=new java.util.ArrayList<>();
        int total=0;
        for(Cast.Part part:parts){
            Recording.Clip clip=render(part.text,part.voice,speed*part.pace/part.pitch,smoothing,part.context);
            double step=clip.rate*(double)part.pitch/rate;
            int count=Math.max(1,(int)Math.ceil(clip.pcm.length/step));
            short[] resampled=new short[count];
            for(int j=0;j<count;j++){
                double x=Math.min(clip.pcm.length-1,j*step);
                int a=(int)x,b=Math.min(clip.pcm.length-1,a+1);
                resampled[j]=(short)(clip.pcm[a]+(clip.pcm[b]-clip.pcm[a])*(x-a));
            }
            part.shape(resampled,rate);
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
            if(!recording.part(index).exists())recording.save(index,renderCast(parts,speed,smoothing(recording)),ticket);
            return null;
        });
    }
    private Recording.Clip obtainCast(Recording recording,int index,java.util.List<Cast.Part> parts,float speed,long ticket,Runnable warning)throws IOException{
        if(recording==null)return renderCast(parts,speed,smoothing(null));
        Recording.Clip clip=recording.read(index);
        if(clip!=null)return clip;
        clip=renderCast(parts,speed,smoothing(recording));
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
            if(!recording.part(index).exists())recording.save(index,render(text,id,speed,smoothing(recording)),ticket);
            return null;
        });
    }
    private Recording.Clip obtain(Recording recording,int index,String text,int id,float speed,
                                  boolean archived,long ticket,Runnable warning)throws IOException{
        if(recording==null)return render(text,id,speed,smoothing(null));
        Recording.Clip clip=recording.read(index);
        if(clip!=null)return clip;
        if(archived)throw new IOException("Recording unavailable");
        clip=render(text,id,speed,smoothing(recording));
        try{recording.save(index,clip,ticket);}catch(IOException ex){main.post(warning);}
        return clip;
    }
    void stop(){
        generation++;waiting=false;Studio.stop();
        if(track!=null){track.release();track=null;}
    }
    void close(){stop();queue.execute(this::unload);}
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
                    }catch(RuntimeException e){failed.run();}
                });
                // Generate one sentence ahead while the current audio is playing.
                if((next!=null||nextParts!=null) && request==generation){
                    try{if(nextParts!=null)obtainCast(recording,index+1,nextParts,speed,ticket,warning);else obtain(recording,index+1,next,id,speed,false,ticket,warning);}catch(Exception ignored){}
                }
            }catch(Exception|LinkageError e){main.post(()->{if(request==generation)failed.run();});}
        });
    }
}

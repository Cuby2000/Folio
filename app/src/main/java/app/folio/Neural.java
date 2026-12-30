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
        if(id==230)return "Lola · Pocket Spanish";
        if(PremiumVoice.is(id))return PremiumVoice.name(id);
        String natural=NaturalVoices.name(id);if(natural!=null)return natural;
        for(int i=0;i<VoicePacks.IDS.length;i++)if(id==VoicePacks.IDS[i])return VoicePacks.NAMES[i];
        return id>=10000?Catalog.of(id).title(id):"Phone";
    }
    private static final ExecutorService queue=Executors.newSingleThreadExecutor();
    private static final ExecutorService playbackIO=Executors.newSingleThreadExecutor();
    private final Handler main;
    private final Context context;
    private volatile int generation;
    volatile boolean backgroundQwen;
    private OfflineTts model;
    private String accent;
    private String cacheKey;
    private Recording.Clip cache;
    private PhoneRender livePhone;
    private String livePhoneKey;
    private AudioTrack track;
    boolean waiting;

    Neural(Context c,Handler h){context=c.getApplicationContext();main=h;}
    private static void copy(InputStream in,File file) throws IOException {
        try(FileOutputStream out=new FileOutputStream(file)){
            byte[] buffer=new byte[65536];
            for(int n;(n=in.read(buffer))!=-1;)out.write(buffer,0,n);
        }
    }
    private File install(int id) throws IOException { synchronized(Neural.class){return installLocked(id);} }
    private File installLocked(int id)throws IOException{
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
        File flag=new File(dir,"ready-voices-v3");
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
        if("zh".equals(language)){
            k.setLexicon(root+"lexicon-us-en.txt,"+root+"lexicon-zh.txt");
            config.setRuleFsts(root+"date-zh.fst,"+root+"phone-zh.fst,"+root+"number-zh.fst");
        }else k.setLang(language);
        return new OfflineTts(null,config);
    }
    private void load(int id) throws IOException {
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
    static boolean assetsReady(Context c,int id){return VoicePacks.installed(c.getNoBackupFilesDir(),id);}
    static void prepareFiles(Context c,int id)throws IOException{
        if(id>=0&&id!=230&&!PremiumVoice.is(id))new Neural(c,new Handler(c.getMainLooper())).install(id);
    }
    void check(int id,String sample,java.util.function.Consumer<String> result){
        queue.execute(()->{
            try{
                Recording.Clip clip=render(sample,id,1f,smoothing(null));
                main.post(()->result.accept(name(id)+" · "+clip.rate+" Hz · "+clip.pcm.length*1000L/clip.rate+" ms"));
            }catch(Exception|LinkageError e){main.post(()->result.accept("Voice test failed · "+e.getMessage()));}
        });
    }
    void warm(int id){
        int request=generation;
        queue.execute(()->{
            if(request!=generation)return;
            try{load(id);}catch(Exception|LinkageError ignored){/* Retry on play. */}
        });
    }
    int smoothing(Recording recording){
        if(recording!=null)return VoiceStyle.fromRecording(recording.voice);
        android.content.SharedPreferences prefs=context.getSharedPreferences("state",0);
        return VoiceStyle.pack(prefs.getInt(VoiceStyle.SMOOTH,prefs.getInt(VoiceStyle.LEGACY_SMOOTH,0)),
            prefs.getInt(VoiceStyle.EXPRESSION,prefs.getInt(VoiceStyle.LEGACY_EXPRESSION,0)));
    }
    static boolean spanish(int id){
        if(id<0)return false;
        if(id==230||PremiumVoice.studio(id)||id==100||id==101||id==102)return true;
        if(id<100)return "es".equals(NaturalVoices.language(id));
        return id>=10000&&"es".equals(Catalog.of(id).locale.getLanguage());
    }
    private Recording.Clip render(String text,int id,float speed,int smoothing)throws IOException{
        return render(text,id,speed,smoothing,"");
    }
    Recording.Clip render(String text,int id,float speed,int smoothing,String delivery)throws IOException{
        return render(text,id,speed,smoothing,delivery,false,speed);
    }
    private Recording.Clip render(String text,int id,float speed,int smoothing,String delivery,boolean previous,float userRate)throws IOException{
        String key=previous+"/"+userRate+"/"+id+"/"+speed+"/"+smoothing+"/"+text+"\u0000"+delivery;
        if(key.equals(cacheKey))return cache;
        load(id);
        boolean es=spanish(id);
        int expression=smoothing/4;
        boolean directed=es||(PremiumVoice.is(id)&&!delivery.isEmpty());
        float pace=VoiceStyle.pace(text,delivery,speed,smoothing);
        if(expression>0&&!delivery.isEmpty()){
            // Slight, repeatable timing variation across occurrences, independent of pronunciation.
            pace=Math.max(.6f,Math.min(2f,pace*(1f+(Math.floorMod(delivery.hashCode(),9)-4)*.003f)));
        }
        String spoken=es?SpanishSpeech.prepare(text):text;
        GeneratedAudio audio=id==230?PocketSpanish.generate(context,model,text,pace):PremiumVoice.is(id)?PremiumVoice.generate(model,text,id,pace,previous,delivery,userRate):model.generate(spoken,VoicePacks.speaker(id),pace);
        float[] raw=audio.getSamples();
        if(raw==null||raw.length==0||audio.getSampleRate()<8000)throw new IOException("Voice returned no audio");
        for(float sample:raw)if(!Float.isFinite(sample))throw new IOException("Voice returned invalid audio");
        short[] pcm;
        if(es&&!previous&&smoothing==0){
            pcm=SpanishSpeech.transparent(raw);
        }else if(directed){
            float[] shaped=VoiceStyle.filter(raw,audio.getSampleRate(),text,delivery,smoothing);
            pcm=SpanishSpeech.finish(shaped,audio.getSampleRate(),text,speed);
            // Retain intentional quiet delivery after whole-utterance level matching.
            if(expression>0&&VoiceExpression.delivery(text,delivery)==VoiceExpression.Mood.SOFT){
                float gain=expression==1?.91f:.79f;
                for(int i=0;i<pcm.length;i++)pcm[i]=(short)Math.round(pcm[i]*gain);
            }
        }
        else if(smoothing!=0){
            pcm=VoiceStyle.pcm(raw,audio.getSampleRate(),text,delivery,smoothing);
        }else{
            pcm=new short[Math.max(4800,raw.length)];
            for(int i=0;i<raw.length;i++)pcm[i]=(short)(32767*Math.max(-1f,Math.min(1f,raw[i])));
        }
        cacheKey=key;cache=new Recording.Clip(pcm,audio.getSampleRate());
        return cache;
    }
    private Recording.Clip renderCast(java.util.List<Cast.Part> parts,float speed,int smoothing)throws IOException{
        return renderCast(parts,speed,smoothing,false,parts.get(0).direction==null?44100:24000);
    }
    private Recording.Clip renderCast(java.util.List<Cast.Part> parts,float speed,int smoothing,boolean previous,int rate)throws IOException{
        // A mixed-engine edition has a fixed sample rate for all sentences.
        java.util.ArrayList<short[]> chunks=new java.util.ArrayList<>();
        int total=0;
        for(Cast.Part part:parts){
            if(part.direction!=null&&model!=null)unload();
            Recording.Clip clip=part.direction!=null?Studio.generate(context,part,speed*part.pace/part.pitch,smoothing):render(part.text,part.voice,speed*part.pace/part.pitch,smoothing,part.context,previous,speed);
            if(part.pitch!=1f){
                // Gentle spectral tilt around the low midrange, before pitch resampling.
                float low=0,alpha=1f-(float)Math.exp(-2*Math.PI*520/clip.rate);
                for(int j=0;j<clip.pcm.length;j++){
                    float sample=clip.pcm[j];
                    low+=alpha*(sample-low);
                    float shaped=sample+(part.pitch-1f)*2f*(sample-2f*low);
                    clip.pcm[j]=(short)Math.max(-32768,Math.min(32767,shaped));
                }
            }
            if(clip.rate==rate&&part.pitch==1f){chunks.add(clip.pcm);total+=clip.pcm.length;continue;}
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
        if(total==0)return new Recording.Clip(new short[rate/20],rate);
        short[] result=new short[Math.max(4800,total)];
        int offset=0;
        for(short[] chunk:chunks){System.arraycopy(chunk,0,result,offset,chunk.length);offset+=chunk.length;}
        return new Recording.Clip(result,rate);
    }
    Future<?> generateCast(Recording recording,int index,java.util.List<Cast.Part> parts,float speed){return generateCast(recording,index,parts,speed,null);}
    Future<?> generateCast(Recording recording,int index,java.util.List<Cast.Part> parts,float speed,String text){
        long ticket=Recording.epoch;
        return queue.submit(()->{
            if(!recording.hasPart(index))recording.save(index,renderCast(parts,speed,smoothing(recording),false,recording.isQwen()?24000:44100),ticket);
            if(!recording.hasPart(index))throw new IOException("Audio was not saved");
            if(recording.isQwen()){
                recording.optimize(index,ticket);
                if(text!=null&&!text.isEmpty()&&QwenAlignment.installed(context)&&!recording.timings(index).isFile())align(recording,index,text,recording.read(index),ticket);
            }
            return null;
        });
    }
    private Recording.Clip obtainCast(Recording recording,int index,java.util.List<Cast.Part> parts,float speed,long ticket,Runnable warning)throws IOException{
        if(recording==null)return renderCast(parts,speed,smoothing(null));
        Recording.Clip clip=recording.read(index);
        if(clip!=null)return clip;
        clip=renderCast(parts,speed,smoothing(recording),false,recording.isQwen()?24000:44100);
        try{recording.saveLive(index,clip,ticket);}catch(IOException ex){main.post(warning);}
        return clip;
    }
    private Recording.Clip align(Recording rec,int index,String text,Recording.Clip clip,long ticket)throws IOException{
        if(clip!=null&&clip.words.length==0&&QwenAlignment.installed(context)){
            clip.words=QwenAlignment.align(context,text,clip);rec.saveWords(index,clip.words,ticket);
        }return clip;
    }
    interface Source { Recording.Clip read(int i)throws IOException; }
    interface WordListener {void word(int sentence,int start,int end);}
    long elapsedMs;
    void readBook(Recording rec,int[] order,long skipMs,int from,java.util.List<String> lines,java.util.List<java.util.List<Cast.Part>> cast,
                  int id,float speed,java.util.function.IntConsumer position,WordListener words,Runnable done,Runnable failed,Runnable warning){
        readBook(rec,order,skipMs,from,lines,cast,id,speed,position,words,done,failed,warning,()->false,null,null);
    }
    void readBook(Recording rec,int[] order,long skipMs,int from,java.util.List<String> lines,java.util.List<java.util.List<Cast.Part>> cast,
                  int id,float speed,java.util.function.IntConsumer position,WordListener words,Runnable done,Runnable failed,Runnable warning,java.util.function.BooleanSupplier growingPhone,String phoneEngine,String phoneVoice){
        long ticket=Recording.epoch;
        boolean qwen=cast!=null&&rec.isQwen();
        boolean phone=order==null&&cast==null&&id<0;
        // A pending synthesis must not occupy the disk reader across a seek.
        final int request=generation+1;
        final java.util.Map<Integer,Future<Recording.Clip>> pending=new java.util.HashMap<>();
        stream(from,lines.size(),qwen,skipMs,i->{
            if(order!=null){
                Recording.Clip saved=rec.read(order[i]);
                if(saved==null)throw new IOException("Saved audio is missing");
                return saved;
            }
            if(phone){
                Recording.Clip clip=rec.read(i);
                if(clip!=null)return clip;
                if(rec.bibleAudio()&&lines.get(i).isEmpty())return Recording.bibleSilence();
                if(growingPhone.getAsBoolean())return null;
                if(phoneEngine==null||phoneVoice==null)throw new IOException("Device voice audio is not generated yet");
                Future<Recording.Clip> task=pending.get(i);
                if(task==null){
                    task=queue.submit(()->{
                        if(request!=generation)return null;
                        Recording.Clip result=renderPhone(phoneEngine,phoneVoice,lines.get(i),speed,smoothing(rec),()->request!=generation);
                        if(request!=generation)return null;
                        if(rec.bibleAudio())result=Recording.bibleRate(result);
                        try{rec.saveLive(i,result,ticket);rec.saveWords(i,result.words,ticket);}catch(IOException error){main.post(warning);}
                        return result;
                    });pending.put(i,task);
                }
                if(!task.isDone())return null;
                pending.remove(i);
                try{return task.get();}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IOException(e);}
                catch(java.util.concurrent.ExecutionException e){throw new IOException(e.getCause());}
            }
            if(cast!=null){
                if(rec.bibleAudio()&&lines.get(i).isEmpty())
                    return obtainCast(rec,i,java.util.Collections.emptyList(),speed,ticket,warning);
                if(qwen){
                    Recording.Clip saved=rec.read(i);if(saved!=null){pending.remove(i);return saved;}
                    Future<Recording.Clip> task=pending.get(i);
                    if(task==null){
                        task=queue.submit(()->{
                            if(request!=generation)return null;
                            Recording.Clip clip=obtainCast(rec,i,cast.get(i),speed,ticket,warning);
                            // Alignment remains a background operation; speech never waits on it.
                            if(QwenAlignment.installed(context)&&clip.words.length==0&&!backgroundQwen)queue.execute(()->{try{align(rec,i,lines.get(i),clip,ticket);}catch(IOException ignored){}});
                            return clip;
                        });
                        pending.put(i,task);
                    }
                    if(!task.isDone())return null; // poll without holding playbackIO
                    pending.remove(i);
                    try{return task.get();}
                    catch(InterruptedException e){Thread.currentThread().interrupt();throw new IOException(e);}
                    catch(java.util.concurrent.ExecutionException e){throw new IOException(e.getCause());}
                }
                return obtainCast(rec,i,cast.get(i),speed,ticket,warning);
            }
            Recording.Clip clip=rec.read(i);
            if(clip!=null)return clip;
            clip=BreathGroup.narrate(this,rec,lines,i,id,speed,smoothing(rec),ticket,()->main.post(warning));
            try{rec.saveLive(i,clip,ticket);}catch(IOException ex){main.post(warning);}
            return clip;
        },position,words,done,failed,qwen||order!=null||phone);
    }
    private void closeLivePhone(){if(livePhone!=null){livePhone.close();livePhone=null;livePhoneKey=null;}}
    private Recording.Clip renderPhone(String engine,String voice,String text,float speed,int style,java.util.function.BooleanSupplier cancelled)throws Exception{
        String key=engine+"|"+voice;
        try{
            if(livePhone==null||!key.equals(livePhoneKey)){closeLivePhone();livePhone=new PhoneRender(context);livePhone.prepare(engine,voice,cancelled);livePhoneKey=key;}
            return livePhone.preview(text,speed,style,cancelled);
        }catch(Exception e){closeLivePhone();throw e;}
    }
    private File previewRoot(){return new File(context.getNoBackupFilesDir(),"generated-voice-previews");}
    private Recording.Clip readPreview(File root,String key){
        GeneratedPreviewCache.Audio audio=GeneratedPreviewCache.read(root,key);
        return audio==null?null:new Recording.Clip(audio.pcm,audio.rate);
    }
    private boolean savePreview(File root,String key,Recording.Clip clip,long budget){
        // Save before audio is delivered to the player, not after listening finishes.
        // Full storage must not prevent the user hearing the voice.
        try{GeneratedPreviewCache.save(root,key,new GeneratedPreviewCache.Audio(clip.rate,clip.pcm),budget);return true;}
        catch(IOException error){android.util.Log.w("Folio","Unable to save preview",error);return false;}
    }
    private String naturalPreviewKey(int id,String text,float speed,int style){
        return GeneratedPreviewCache.key(style==0?"natural-sherpa-1.13.8-v1":"natural-global-style-v1",String.valueOf(id),text,Float.toString(speed),String.valueOf(style));
    }
    boolean hasNarratorPreview(int id,String text,float speed){
        return GeneratedPreviewCache.file(previewRoot(),naturalPreviewKey(id,text,speed,smoothing(null))).isFile();
    }
    void preview(String text,int id,float speed,java.util.function.Consumer<Boolean> playing,Runnable done,Runnable failed){
        int style=smoothing(null);
        String key=naturalPreviewKey(id,text,speed,style);
        previewStream(java.util.Collections.singletonList(key),i->render(text,id,speed,style),false,
            (i,hit)->{if(!waiting)playing.accept(hit);},done,failed);
    }
    void previewPhone(String text,String engine,String voice,String locale,float speed,java.util.function.Consumer<Boolean> playing,Runnable done,Runnable failed){
        String version="";
        try{version=context.getPackageManager().getPackageInfo(engine,0).versionName;}catch(Exception ignored){}
        int style=smoothing(null);
        String key=GeneratedPreviewCache.key("android-tts-style-v1",engine,version,voice,locale,text,Float.toString(speed),String.valueOf(style));
        final int request=generation+1;
        previewStream(java.util.Collections.singletonList(key),i->{
            try(PhoneRender phone=new PhoneRender(context)){
                phone.prepare(engine,voice,()->request!=generation);
                return phone.preview(text,speed,style,()->request!=generation);
            }catch(Exception e){throw new IOException("Device preview unavailable",e);}
        },false,(i,hit)->{if(!waiting)playing.accept(hit);},done,failed);
    }
    void previewSampleFile(File file,int id,String text,float speed,java.util.function.Consumer<Boolean> playing,Runnable done,Runnable failed){
        int style=smoothing(null);final int request=generation+1;
        String key=GeneratedPreviewCache.key("downloaded-style-v1",String.valueOf(id),String.valueOf(file.length()),VoicePreviewCache.VERSION,String.valueOf(style));
        previewStream(java.util.Collections.singletonList(key),i->{
            Recording.Clip clip=SampleDecode.read(file,()->request!=generation);
            return new Recording.Clip(VoiceStyle.pcm(clip.pcm,clip.rate,text,"",style),clip.rate);
        },false,(i,hit)->{if(!waiting)playing.accept(hit);},done,failed);
    }
    private java.util.List<String> demoKeys(java.util.List<Cast.Part> parts,boolean previous,int style){
        java.util.ArrayList<String> keys=new java.util.ArrayList<>();
        for(Cast.Part part:parts)keys.add(GeneratedPreviewCache.key(style==0?"cast-preview-v2-rate24":"cast-global-style-v1-rate24",
            part.direction==null?"sherpa-1.13.8":Studio.previewModelKey(context),
            String.valueOf(part.voice),part.text,part.character,part.language,part.direction,part.context,
            String.valueOf(part.pace),String.valueOf(part.pitch),String.valueOf(previous),String.valueOf(style)));
        return keys;
    }
    private boolean hasQwen(java.util.List<Cast.Part> parts){for(Cast.Part p:parts)if(p.direction!=null)return true;return false;}
    void demo(java.util.List<Cast.Part> parts,boolean previous,java.util.function.BiConsumer<Integer,Boolean> position,Runnable done,Runnable failed){
        int style=previous?9:smoothing(null);
        previewStream(demoKeys(parts,previous,style),i->renderCast(java.util.Collections.singletonList(parts.get(i)),1f,style,previous,24000),hasQwen(parts),position,done,failed);
    }
    boolean hasCastPreview(java.util.List<Cast.Part> parts){return demoSaved(previewRoot(),parts);}
    boolean demoSaved(File root,java.util.List<Cast.Part> parts){
        if(parts.isEmpty())return false;
        for(String key:demoKeys(parts,false,smoothing(null)))if(!GeneratedPreviewCache.file(root,key).isFile())return false;
        return true;
    }
    void playDemo(File root,java.util.List<Cast.Part> parts,java.util.function.BiConsumer<Integer,Boolean> position,Runnable done,Runnable failed){
        int style=smoothing(null);
        previewStream(root,DemoAudioStore.BUDGET,demoKeys(parts,false,style),i->renderCast(java.util.Collections.singletonList(parts.get(i)),1f,style,false,24000),hasQwen(parts),position,done,failed);
    }
    /** Generate every model into a staging generation. Keep the old one on cancel or failure. */
    void regenerateDemo(DemoAudioStore store,java.util.Map<Integer,java.util.List<Cast.Part>> plans,
                        java.util.function.BiConsumer<Integer,Integer> progress,Runnable done,java.util.function.Consumer<String> failure){
        stop();int request=generation,style=smoothing(null);
        queue.execute(()->{
            File stage=null;
            try{
                stage=store.stage();int total=0,count=0;
                for(java.util.List<Cast.Part> p:plans.values())total+=p.size();
                final int target=total;
                for(java.util.List<Cast.Part> parts:plans.values()){
                    java.util.List<String> keys=demoKeys(parts,false,style);
                    for(int i=0;i<parts.size();i++){
                        if(generation!=request)throw new java.util.concurrent.CancellationException();
                        Recording.Clip clip=renderCast(java.util.Collections.singletonList(parts.get(i)),1f,style,false,24000);
                        if(generation!=request)throw new java.util.concurrent.CancellationException();
                        GeneratedPreviewCache.save(stage,keys.get(i),new GeneratedPreviewCache.Audio(clip.rate,clip.pcm),DemoAudioStore.BUDGET);
                        int current=++count;main.post(()->{if(generation==request)progress.accept(current,target);});
                    }
                }
                for(java.util.List<Cast.Part> parts:plans.values())for(String key:demoKeys(parts,false,style))
                    if(GeneratedPreviewCache.read(stage,key)==null)throw new IOException("Demo audio exceeds storage limit or is incomplete");
                if(generation!=request)throw new java.util.concurrent.CancellationException();
                store.publish(stage);stage=null;
                main.post(()->{if(generation==request)done.run();});
            }catch(Exception|LinkageError e){String reason=e.getMessage()==null?"Generation failed":e.getMessage();main.post(()->{if(generation==request)failure.accept(reason);});}
            finally{if(stage!=null)store.discard(stage);}
        });
    }
    /** Cached clips use disk playback, never wait behind a native model load. Misses synthesize on the
     * existing serialized worker and save there, so a completed clip survives stopping or changing voices. */
    private void previewStream(java.util.List<String> keys,Source generate,boolean qwen,java.util.function.BiConsumer<Integer,Boolean> position,Runnable done,Runnable failed){
        previewStream(previewRoot(),GeneratedPreviewCache.BUDGET,keys,generate,qwen,position,done,failed);
    }
    private void previewStream(File root,long budget,java.util.List<String> keys,Source generate,boolean qwen,java.util.function.BiConsumer<Integer,Boolean> position,Runnable done,Runnable failed){
        final int request=generation+1;
        final java.util.Map<Integer,Future<Recording.Clip>> pending=new java.util.HashMap<>();
        final java.util.concurrent.ConcurrentHashMap<Integer,Boolean> hits=new java.util.concurrent.ConcurrentHashMap<>();
        final java.util.concurrent.atomic.AtomicBoolean warned=new java.util.concurrent.atomic.AtomicBoolean();
        stream(0,keys.size(),qwen,0,i->{
            String key=keys.get(i);
            Future<Recording.Clip> task=pending.get(i);
            if(task==null){
                Recording.Clip saved=readPreview(root,key);
                if(saved!=null){hits.put(i,true);return saved;}
                task=queue.submit(()->{
                    if(request!=generation)return null;
                    // Another just-completed request may have saved the same sample in the meantime.
                    Recording.Clip clip=readPreview(root,key);
                    if(clip!=null){hits.put(i,true);return clip;}
                    clip=generate.read(i);
                    if(clip!=null&&(!qwen||request==generation)&&!savePreview(root,key,clip,budget)&&warned.compareAndSet(false,true))
                        main.post(()->{if(request==generation)Ui.notifyUser("Could not save voice sample. Check device storage.");});
                    hits.put(i,false);return clip;
                });
                pending.put(i,task);
            }
            if(!task.isDone())return null;
            pending.remove(i);
            try{return task.get();}
            catch(InterruptedException e){Thread.currentThread().interrupt();throw new IOException(e);}
            catch(ExecutionException e){throw new IOException(e.getCause());}
        },i->position.accept(i,Boolean.TRUE.equals(hits.get(i))),null,done,failed,true);
    }
    // All stream state lives on the main looper. Only synthesis and disk IO
    // use the worker. A seek invalidates both pending renders and writes.
    private void stream(int from,int end,boolean qwen,long skipMs,Source source,java.util.function.IntConsumer position,WordListener words,Runnable done,Runnable failed,boolean diskPlayback){
        stop();
        waiting=true;
        int request=generation;
        elapsedMs=skipMs;
        class Pump implements Runnable {
            final java.util.ArrayDeque<Recording.Clip> ready=new java.util.ArrayDeque<>();
            final java.util.ArrayDeque<Long> boundaries=new java.util.ArrayDeque<>();
            final java.util.ArrayDeque<WordTiming[]> wordQueue=new java.util.ArrayDeque<>();
            long sentenceStart;int lastWord=-1,lastEnd=-1,lastSentence=-1;
            int next=from,current=from,offset,rate;
            boolean queued;
            long written,head,produced;
            boolean enoughToStart(){
                return diskPlayback?!ready.isEmpty():!qwen||QwenBuffer.start(produced-head,ready.size(),next>=end&&!loading,broken);
            }
            boolean loading,broken,scheduled;
            void fill(){
                if(loading||broken||next>=end||generation!=request)return;
                if(qwen?!QwenBuffer.canProduce(produced-head,next-current):next-current>=4)return;
                loading=true;
                int index=next++;
                (diskPlayback?playbackIO:queue).execute(()->{
                    if(generation!=request)return;
                    try{
                        Recording.Clip clip=source.read(index);
                        main.post(()->{
                            if(generation!=request)return;
                            loading=false;
                            if(clip==null){
                                next=index;
                                main.postDelayed(()->{if(generation==request)fill();},150);
                                return;
                            }
                            if(index==from&&skipMs>0){
                                int skip=(int)Math.min(clip.pcm.length-1,skipMs*clip.rate/1000);
                                sentenceStart=-skip;produced=-skip;offset=skip;
                            }
                            ready.add(clip);produced+=clip.pcm.length;fill();schedule(0);
                        });
                    }catch(Exception|LinkageError e){
                        main.post(()->{if(generation==request){loading=false;broken=true;schedule(0);}});
                    }
                });
            }
            void schedule(int delay){
                if(!scheduled){scheduled=true;main.postDelayed(this,delay);}
            }
            void open(int hz){
                rate=hz;
                int min=AudioTrack.getMinBufferSize(rate,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT);
                track=new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(Math.max(min*2,rate/3)).build();
            }
            public void run(){
                scheduled=false;
                if(generation!=request)return;
                if(previewPaused){schedule(50);return;}
                try{
                    if(track!=null){
                        long raw=Integer.toUnsignedLong(track.getPlaybackHeadPosition());
                        head+=(raw-head)&0xffffffffL;
                        while(!boundaries.isEmpty()&&head>=boundaries.peek()){
                            sentenceStart=boundaries.remove();if(!wordQueue.isEmpty())wordQueue.remove();
                            if(++current==end){stop();done.run();return;}
                            elapsedMs=(head-sentenceStart)*1000/rate;position.accept(current);
                            if(generation!=request)return;
                            fill();
                        }
                    }
                    if(rate>0)elapsedMs=(head-sentenceStart)*1000/rate;
                    if(words!=null&&!wordQueue.isEmpty()){
                        WordTiming word=WordTiming.at(wordQueue.peek(),head-sentenceStart);if(word!=null&&Ui.prefs().getBoolean("karaoke",false))word=word.detail(head-sentenceStart);
                        int a=word==null?0:word.start,b=word==null?0:word.end;
                        if(a!=lastWord||b!=lastEnd||current!=lastSentence){lastWord=a;lastEnd=b;lastSentence=current;words.word(current,a,b);}
                    }
                    if(ready.isEmpty()&&boundaries.isEmpty()){
                        if(broken)throw new IllegalStateException();
                        if(!waiting){waiting=true;position.accept(current);}
                        fill();
                        return; // Producer wakes us.
                    }
                    if(waiting&&boundaries.isEmpty()&&!enoughToStart()){fill();return;}
                    while(!ready.isEmpty()){
                        Recording.Clip clip=ready.peek();
                        if(track==null)open(clip.rate);
                        if(clip.rate!=rate||clip.pcm.length==0)throw new IllegalStateException();
                        int n=track.write(clip.pcm,offset,clip.pcm.length-offset,AudioTrack.WRITE_NON_BLOCKING);
                        if(n<0)throw new IllegalStateException();
                        if(n==0)break;
                        if(!queued){wordQueue.add(clip.words);queued=true;}
                        written+=n;offset+=n;
                        if(waiting){
                            waiting=false;track.play();elapsedMs=(head-sentenceStart)*1000/rate;position.accept(current);
                            if(generation!=request)return;
                        }
                        if(offset<clip.pcm.length)break;
                        ready.remove();offset=0;queued=false;boundaries.add(written);
                    }
                    schedule(16);
                }catch(RuntimeException e){stop();failed.run();}
            }
        }
        new Pump().fill();
    }
    Future<?> generate(Recording recording,int index,java.util.List<String> lines,int id,float speed){
        long ticket=Recording.epoch;
        return queue.submit(()->{
            if(!recording.hasPart(index))recording.save(index,BreathGroup.narrate(this,recording,lines,index,id,speed,smoothing(recording),ticket,()->{}),ticket);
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
        try{recording.saveLive(index,clip,ticket);}catch(IOException ex){main.post(warning);}
        return clip;
    }
    private boolean previewPaused;
    void pausePreview(boolean paused){
        previewPaused=paused;
        if(track!=null&&track.getState()==AudioTrack.STATE_INITIALIZED){
            if(paused)track.pause();else track.play();
        }
    }
    void stop(){
        previewPaused=false;
        generation++;waiting=false;if(!backgroundQwen)Studio.stop();
        if(track!=null){track.release();track=null;}
    }
    void close(){stop();queue.execute(this::closeLivePhone);if(!backgroundQwen)queue.execute(this::unload);}
    void removeVoice(int id,java.util.function.Consumer<String> result){
        stop();queue.execute(()->{String error=null;try{unload();if(id==-2)Studio.removePrepared(context);else VoiceStorage.remove(context,id);}catch(Exception e){error=e.getMessage()==null?"Could not remove voice":e.getMessage();}String status=error;main.post(()->result.accept(status));});
    }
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

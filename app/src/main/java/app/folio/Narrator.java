package app.folio;

import android.widget.Toast;
import android.app.*;
import android.content.*;
import android.media.*;
import android.media.session.*;
import android.os.*;
import android.speech.tts.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

public class Narrator extends Service {
    static final String SAMPLE="sample";
    static final String STORY="The sun was still below the horizon when Mara climbed the last of the lighthouse stairs. Beyond the glass, the sea stretched out like a sheet of hammered silver.\n\nShe set her mug on the windowsill and listened. Somewhere in the mist, a bell rang twice.\n\nThere was no buoy on this side of the island, and the ferry had stopped running in October. She reached for the brass telescope her father had left her.\n\nAt first she saw only the slow rise and fall of the water. Then a patch of red appeared between the waves. It was a little boat, no longer than a kitchen table, with a single bright sail.\n\nMara hurried down to the beach. By the time she reached the shore, the boat was resting on the sand. Inside lay a small brass bell and an envelope with her name on it.\n\nShe knew that handwriting. With trembling fingers she opened the envelope and unfolded a map of the island. Someone had drawn a little star where the old lighthouse used to stand.";
    final Handler main=new Handler(Looper.getMainLooper());
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    final class Link extends Binder { Narrator get(){ return Narrator.this; } }
    public IBinder onBind(Intent i){return new Link();}
    Runnable update;
    SharedPreferences prefs,books;
    String id,title="Folio",error;
    List<String> lines=Collections.emptyList();
    BibleVerses bible=BibleVerses.EMPTY;
    String speechIdentity="";
    int sourceIndex(int index){return archive!=null&&order!=null?order[index]:index;}
    String displayLine(int index){return bible.display(sourceIndex(index),lines.get(index));}
    String bookHeading(int index){
        if(archive!=null)return "";
        for(Chapters.Entry entry:chapters)
            if(entry.bible&&entry.level==2&&entry.position==index&&
                !Chapters.bibleBookLabel(lines.get(index)))return entry.title;
        return "";
    }
    boolean verseStart(int index){return bible.starts(sourceIndex(index));}
    List<String> speechLines(){return archive==null?bible.speech(lines):lines;}
    PdfPageMap pdfPages=PdfPageMap.EMPTY;
    List<Chapters.Entry> chapters=Collections.emptyList();
    int pos,start,end,revision,loadCount;
    boolean playing,ready,loading;
    boolean autoPlay,phonePending,sessionStarted;
    final Runnable expire=()->{if(!playing)finishSession();};
    TextToSpeech engine;
    List<Voice> voices=new ArrayList<>();
    Voice voice;
    Neural neural;
    Soundscape soundscape;
    private final java.util.concurrent.ExecutorService ambienceWorker=java.util.concurrent.Executors.newSingleThreadExecutor();
    AmbienceTimeline ambienceTimeline;
    void updateSoundscape(){
        if(soundscape==null)return;
        int source=archive==null?pos:order!=null&&pos>=0&&pos<order.length?order[pos]:-1;
        boolean audible=playing&&!loading&&!neural.waiting&&(!phoneSpeech()||phoneStarted>0);
        soundscape.update(ambienceTimeline==null?null:ambienceTimeline.at(source),audible);
    }
    int speaker;
    Runnable previewFinished,voicesUpdated,previewStarted,previewError;
    String previewToken;
    boolean choosing,making,warned;
    // Translation is a foreground data-sync task, independent of its dialog.
    String translationTitle="",translationStatus="";
    int translationPercent=-1;
    private Runnable translationCancel;
    private PowerManager.WakeLock translationLock;
    private long lastTranslationNotice;
    boolean translating(){return translationCancel!=null;}
    boolean beginTranslation(String name,Runnable cancel){
        if(making||rendering()||recoveringRender||castDownloading||loading)return false;
        pause();finishSession();main.removeCallbacks(expire);
        translationTitle=name;translationStatus="Preparing…";translationPercent=-1;translationCancel=cancel;making=true;
        try{
            getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("folio_translation","Book translation",NotificationManager.IMPORTANCE_LOW));
            startForegroundService(new Intent(this,Narrator.class).setAction("translation-started"));
            if(Build.VERSION.SDK_INT>=29)startForeground(1,translationNotification(),android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            else startForeground(1,translationNotification());
            translationLock=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"Folio:translation");
            translationLock.setReferenceCounted(false);translationLock.acquire(6*60*60*1000L);
            refresh();return true;
        }catch(RuntimeException e){finishTranslation("Could not start background translation. Please retry.");return false;}
    }
    Notification translationNotification(){
        PendingIntent open=PendingIntent.getActivity(this,7,new Intent(this,Reader.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this,"folio_translation").setSmallIcon(R.drawable.notification_folio)
            .setContentTitle(translationTitle).setContentText(translationStatus).setContentIntent(open)
            .setOnlyAlertOnce(true).setOngoing(true).setProgress(100,Math.max(0,translationPercent),translationPercent<0)
            .addAction(R.drawable.notification_stop,"Pause translation",command("translation-stop")).build();
    }
    void translationProgress(String status,int percent){
        if(!translating())return;
        translationStatus=status;translationPercent=percent;
        long now=SystemClock.elapsedRealtime();
        if(now-lastTranslationNotice>=1000||percent==100){lastTranslationNotice=now;getSystemService(NotificationManager.class).notify(1,translationNotification());refresh();}
    }
    void pauseTranslation(){if(translating()){translationCancel.run();translationProgress("Pausing · saving progress…",-1);}}
    void finishTranslation(String status){
        if(!translating())return;
        translatingCleanup();
        stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();
        getSystemService(NotificationManager.class).notify(7,new Notification.Builder(this,"folio_translation")
            .setSmallIcon(R.drawable.notification_folio).setContentTitle("Book translation").setContentText(status)
            .setStyle(new Notification.BigTextStyle().bigText(status)).setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(this,7,new Intent(this,Reader.class),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE)).build());
        refresh();message(status);
    }
    private void translatingCleanup(){
        translationCancel=null;making=false;translationTitle="";translationStatus="";translationPercent=-1;
        if(translationLock!=null&&translationLock.isHeld())translationLock.release();translationLock=null;
    }

    volatile PhoneAudio capture;
    Recording archive;
    int[] order;
    String layout;
    File recordings(){return new File(getFilesDir(),"recordings");}
    String family(String book){return prefs.getString("family."+book,book);}
    String language(String book){return SAMPLE.equals(book)||Cast.EN.equals(book)?"en":Cast.ES.equals(book)?"es":prefs.getString("lang."+book,"");}
    String castLang(){String known=language(id);return prefs.getString("cast.lang."+id,known.startsWith("es")?"es":known.startsWith("en")?"en":Ui.preferred().getLanguage().equals("es")?"es":"en");}
    boolean castEnabled(){return id!=null&&archive==null&&prefs.getBoolean("cast.on."+id,Cast.demo(id));}
    String playbackFailure="";
    static String voiceLanguage(int id){
        if(id<0)return "";
        if(Neural.spanish(id))return "es";
        if(id>=10000)return Catalog.of(id).locale.getLanguage();
        if(id<100)return NaturalVoices.language(id);
        return id==103?"ro":"en";
    }
    int defaultSpeaker(){return prefs.getInt("defaultNaturalVoice",Ui.preferredVoice());}
    int castNarrator(){return Cast.narrator(castLang());}
    int bestModel(String lang,boolean characters){
        return ModelVoices.best(lang,characters,m->m==ModelVoices.QWEN?Studio.installed(this):
            VoicePacks.installed(getNoBackupFilesDir(),ModelVoices.raw(ModelVoices.options(m,lang).get(0))));
    }
    String bookCode(String key){
        String lang=Locale.forLanguageTag(language(key)).getLanguage();
        return lang.isEmpty()?Ui.preferred().getLanguage():lang;
    }
    int defaultFor(String key){
        String lang=bookCode(key);
        int preferred=defaultSpeaker();
        if((prefs.contains("defaultNaturalVoice")||!prefs.getBoolean("autoVoice",true))&&lang.equals(voiceLanguage(preferred))&&Neural.assetsReady(this,preferred))return preferred;
        int model=bestModel(lang,false);
        if(model>=0&&model!=ModelVoices.QWEN)return ModelVoices.raw(ModelVoices.options(model,lang).get(0));
        if("en".equals(lang)||"es".equals(lang))return Cast.narrator(lang);
        int fallback=SetupRules.narrator(Locale.forLanguageTag(lang));
        return lang.equals(voiceLanguage(fallback))&&Neural.assetsReady(this,fallback)?fallback:-1;
    }
    boolean detecting(){return castEnabled()&&!studioSingle();}
    void detect(boolean enabled){
        if(studio()){useStudio(true,!enabled);return;}
        String lang=bookCode(id);
        boolean manual=prefs.getBoolean("voice.manual."+id,prefs.getBoolean("manualSpeaker."+id,false));
        if(enabled&&!manual&&bestModel(lang,true)==ModelVoices.QWEN){useStudio(true,false);return;}
        if(enabled&&!manual&&!prefs.contains("defaultNaturalVoice")){
            int best=bestModel(lang,true);
            if(best>=0) prefs.edit().putInt("cast.model."+id,best).apply();
        }
        setCast(enabled,lang);
    }
    void setDefaultSpeaker(int value){
        if(value<0)prefs.edit().remove("defaultNaturalVoice").apply();
        else prefs.edit().putInt("defaultNaturalVoice",value).apply();
        if(id!=null&&archive==null&&!prefs.getBoolean("voice.manual."+id,prefs.getBoolean("manualSpeaker."+id,false))){
            pause();speaker=defaultFor(id);saveSettings();
        }
    }
    String castStatus="";
    boolean castDownloading;
    private String plannedLang="";
    private List<String> plannedLines;
    private List<List<Cast.Part>> castParts;
    String studioLanguage(){String known=Director.code(language(id));return known.isEmpty()?Director.code(prefs.getString("cast.lang."+id,Ui.preferred().getLanguage())):known;}
    boolean studio(){return castEnabled()&&Director.supports(studioLanguage())&&prefs.getBoolean("qwen."+id,false);}
    boolean studioSingle(){return studio()&&prefs.getBoolean("qwen.single."+id,false);}
    String studioLabel(){return studioSingle()?VoiceStorage.NAME+" · Narrator":VoiceStorage.NAME+" · Characters";}
    void useStudio(boolean on){useStudio(on,false);}
    void useStudio(boolean on,boolean single){
        if(id==null||archive!=null||making)return;
        String lang=studioLanguage();
        if(on&&!Director.supports(lang)){message("Ultra Natural Voices does not support this language.");return;}
        if(on&&studio()&&studioSingle()==single)return;
        pause();
        prefs.edit().putBoolean("cast.on."+id,on||"es".equals(lang)||"en".equals(lang)).putString("cast.lang."+id,on?lang:"es".equals(lang)?"es":"en")
            .putBoolean("qwen."+id,on).putBoolean("qwen.single."+id,on&&single).apply();
        plannedLines=null;refresh();
    }
    String voiceAssignmentKey(){return "qwen.assign."+(studioSingle()?"single.":"cast.")+id;}
    Map<String,Integer> assignedVoices(){
        Map<String,Integer> choices=new TreeMap<>();try{org.json.JSONObject json=new org.json.JSONObject(prefs.getString(voiceAssignmentKey(),"{}"));java.util.Iterator<String> keys=json.keys();while(keys.hasNext()){String key=keys.next();int voice=json.optInt(key,-1);if(ModelVoices.valid(ModelVoices.normalized(voice),studioLanguage()))choices.put(key,voice);}}catch(Exception ignored){}return choices;
    }
    void assignQwenVoice(String character,int voice){
        if(!studio()||loading||making||rendering()){message("Stop audiobook generation before changing voices.");return;}
        Map<String,Integer> choices=assignedVoices();if(voice<0)choices.remove(character);else if(ModelVoices.valid(ModelVoices.normalized(voice),studioLanguage()))choices.put(character,voice);else return;
        org.json.JSONObject json=new org.json.JSONObject();for(Map.Entry<String,Integer> e:choices.entrySet())try{json.put(e.getKey(),e.getValue());}catch(org.json.JSONException ignored){}
        pause();prefs.edit().putString(voiceAssignmentKey(),json.toString()).apply();plannedLines=null;refresh();
    }
    String planId="";
    List<List<Cast.Part>> castPlan(){
        String lang=studio()?studioLanguage():castLang();
        if(plannedLines!=lines||!lang.equals(plannedLang)){
            int model=studio()?ModelVoices.QWEN:ModelVoices.SUPER;
            Map<String,Integer> choices=studio()?assignedVoices():new TreeMap<>();
            if(studio()&&!choices.containsKey("Narrator")){
                String other="qwen.assign."+(studioSingle()?"cast.":"single.")+id;
                try{
                    int ref=new org.json.JSONObject(prefs.getString(other,"{}")).optInt("Narrator",-1);
                    if(ModelVoices.valid(ModelVoices.normalized(ref),lang))choices.put("Narrator",ref);
                }catch(org.json.JSONException ignored){}
            }
            if(!studio()&&speaker>=0&&speaker<100&&lang.equals(voiceLanguage(speaker)))model=ModelVoices.KOKORO;
            if(!studio()&&prefs.getInt("cast.model."+id,-1)==ModelVoices.KOKORO&&ModelVoices.supports(ModelVoices.KOKORO,lang)&&VoicePacks.installed(getNoBackupFilesDir(),3))model=ModelVoices.KOKORO;
            if(!studio()&&speaker>=0&&(model==ModelVoices.KOKORO?speaker<100:speaker>=200&&speaker<220)){
                int ref=ModelVoices.encode(model,speaker);
                if(ModelVoices.valid(ref,lang))choices.put("Narrator",ref);
            }
            castParts=ModelVoices.plan(speechLines(),lang,model,studioSingle(),0,72,choices);
            // A selected Piper or Pocket narrator can read prose alongside the cast.
            if(!studio()&&speaker>=100&&!PremiumVoice.is(speaker)&&Neural.assetsReady(this,speaker)){
                for(List<Cast.Part> row:castParts)for(int i=0;i<row.size();i++){
                    Cast.Part p=row.get(i);
                    if("Narrator".equals(p.character))row.set(i,Director.withVoice(p,speaker));
                }
            }
            Map<String,String> identity=new TreeMap<>();
            for(List<Cast.Part> row:castParts)for(Cast.Part p:row)
                identity.putIfAbsent(p.character,ModelVoices.partRef(p)+"/"+p.voice+"/"+p.pitch+"/"+p.pace);
            planId=ModelVoices.MODELS[model]+" v2 "+UUID.nameUUIDFromBytes(identity.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            plannedLang=lang;plannedLines=lines;
        }
        return castParts;
    }
    boolean castReady(){
        if(studio()){
            if(!Studio.installed(this))return false;
            for(int saved:assignedVoices().values()){
                int ref=ModelVoices.normalized(saved);
                if(ModelVoices.model(ref)!=ModelVoices.QWEN&&!VoicePacks.installed(getNoBackupFilesDir(),ModelVoices.raw(ref)))return false;
            }
            return true;
        }
        for(int voice:Cast.packs(castLang()))if(!VoicePacks.installed(getNoBackupFilesDir(),voice))return false;
        return true;
    }
    boolean queueMissingCharacterVoices(){
        boolean queued=false;
        for(int saved:assignedVoices().values()){
            int ref=ModelVoices.normalized(saved),raw=ModelVoices.raw(ref);
            if(ModelVoices.model(ref)!=ModelVoices.QWEN&&!VoicePacks.installed(getNoBackupFilesDir(),raw)){DownloadWork.voice(this,raw);queued=true;}
        }
        if(queued)message("Selected character voices queued. See Downloads.");
        return queued;
    }
    void setCast(boolean enabled,String lang){
        if(id==null||archive!=null||making)return;
        pause();prefs.edit().putBoolean("cast.on."+id,enabled).putString("cast.lang."+id,lang).putBoolean("qwen."+id,false).apply();
        plannedLines=null;
        refresh();
    }
    void downloadCast(String lang){
        if(castDownloading)return;
        castDownloading=true;castStatus="Preparing voices…";refresh();
        new Thread(()->{
            try{
                LinkedHashSet<Integer> ids=new LinkedHashSet<>();
                if(!"es".equals(lang))for(int v:Cast.packs("en"))ids.add(v);
                if(!"en".equals(lang))for(int v:Cast.packs("es"))ids.add(v);
                int i=0,total=ids.size();
                for(int voice:ids){
                    final int current=++i;
                    VoicePacks.download(getNoBackupFilesDir(),voice,p->main.post(()->{
                        castStatus="Voice pack "+current+"/"+total+" · "+p+"%";refresh();
                    }));
                }
                main.post(()->{castDownloading=false;castStatus="";refresh();message("Character voices ready. Tap Play.");});
            }catch(Exception ex){main.post(()->{castDownloading=false;castStatus="";refresh();message("Character voices: "+VoicePacks.failure(ex));});}
        },"Folio cast downloads").start();
    }
    String audioGroup(String book){return TranslationJob.group(family(book),language(book));}
    Recording edition(){
        String name=castEnabled()?("es".equals(castLang())?"Character cast · ": "Character cast · ")+castLang():speaker>=0?Neural.name(speaker):voice==null?"Phone":voice.getName();
        int voiceStyle=neural.smoothing(null);
        if(castEnabled()?"es".equals(castLang()):Neural.spanish(speaker))
            name+=VoiceSmooth.suffix(VoiceStyle.smooth(voiceStyle))+VoiceExpression.suffix(VoiceStyle.expression(voiceStyle));
        if(castEnabled()?"es".equals(castLang()):Neural.spanish(speaker))name+=" · Narration v5";
        if(studio()){String version="es".equals(studioLanguage())?"Qwen ES v1":"Qwen "+studioLanguage().toUpperCase(java.util.Locale.ROOT)+" v1";name=(studioSingle()?"Single narrator · ":"Character cast · ")+version;Map<String,Integer> choices=assignedVoices();if(!choices.isEmpty())name+=" · custom "+UUID.nameUUIDFromBytes(choices.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));}
        if(voiceStyle!=0){
            if(!studio()&&(castEnabled()?"es".equals(castLang()):Neural.spanish(speaker)))name+=" · Global voice style v1";
            else name+=VoiceStyle.suffix(voiceStyle);
        }
        if(castEnabled()){castPlan();name+=" · "+planId;}
        if(bible.active()){
            name+=" · headings "+speechIdentity;
            name+=Recording.BIBLE_SUFFIX;
        }
        return new Recording(recordings(),id,title,name,speed,lines.size(),layout);
    }
    void saveWarning(){
        if(!warned){
            warned=true;
            message(Ui.s(R.string.ui_audio_could_not_be_saved_check_stora));
        }
    }
    long sleepAt;
    final Runnable sleep=()->{sleepAt=0;pause();refresh();};
    void timer(int minutes){
        main.removeCallbacks(sleep);
        sleepAt=minutes==0?0:SystemClock.elapsedRealtime()+minutes*60000L;
        if(minutes>0)main.postDelayed(sleep,minutes*60000L);
        refresh();
    }
    boolean afterSentence;
    void savePhone(PhoneAudio data){
        if(worker.isShutdown())return;
        worker.execute(()->{
            try{Recording.Clip clip=data.clip();if(data.recording.bibleAudio())clip=Recording.bibleRate(clip);data.recording.saveLive(data.index,clip,data.ticket);data.recording.saveWords(data.index,clip.words,data.ticket);}
            catch(IOException e){main.post(this::saveWarning);}
        });
    }
    float speed;
    MediaSession session;
    AudioManager audio;
    AudioFocusRequest focus;
    PowerManager.WakeLock lock,renderLock;
    volatile QwenJob renderJob;
    boolean phoneInitialized,savedPhonePlayback;
    String lastRenderStatus="";
    private static final String RENDER_BOOK="qwen.resume.book",RENDER_EDITION="qwen.resume.edition",RENDER_FROM="qwen.resume.from";
    boolean recoveringRender;
    void clearRenderResume(){prefs.edit().remove(RENDER_BOOK).remove(RENDER_EDITION).remove(RENDER_FROM).commit();}
    void recoverRender(String key){
        if(!key.equals(prefs.getString(RENDER_BOOK,""))||rendering()||loading)return;
        boolean phone=!castEnabled()&&speaker<0;
        if(phone&&!phoneInitialized)return; // Voice selection is finalized by TextToSpeech.onInit.
        boolean available=castEnabled()?castReady():phone?ready&&voice!=null:Neural.assetsReady(this,speaker);
        if(!available||!edition().dir.getName().equals(prefs.getString(RENDER_EDITION,""))){
            clearRenderResume();recoveringRender=false;
            lastRenderStatus="Saved audio kept. Voice or book changed; tap Generate Audio to resume.";
            if(!playing)stopForeground(STOP_FOREGROUND_REMOVE);
            refresh();return;
        }
        startRender(prefs.getInt(RENDER_FROM,pos));
    }
    final BroadcastReceiver noisy=new BroadcastReceiver(){
        public void onReceive(Context c,Intent i){pause();if(previewFinished!=null)previewFinished.run();}
    };
    void refresh(){if(update!=null)update.run();}
    void message(String s){Ui.notifyUser(s);}
    public void onCreate(){
        super.onCreate();
        prefs=getSharedPreferences("state",0);
        soundscape=new Soundscape(this,main,prefs);
        books=getSharedPreferences("books",0);
        Recording.codec=new OpusStorage(this);
        neural=new Neural(this,main);
        speaker=prefs.getInt("neuralVoice",Ui.preferredVoice());
        if(speaker>=0 && VoicePacks.installed(getNoBackupFilesDir(),speaker))neural.warm(speaker);
        speed=prefs.getFloat("speed",1f);
        audio=getSystemService(AudioManager.class);
        lock=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"Folio:reading");
        lock.setReferenceCounted(false);
        renderLock=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"Folio:Qwen render");
        renderLock.setReferenceCounted(false);
        AudioAttributes attrs=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
        focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attrs)
            .setOnAudioFocusChangeListener(change->{if(change<0){pause();if(previewFinished!=null)previewFinished.run();}},main).build();
        registerReceiver(noisy,new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("read",Ui.s(R.string.ui_narration),NotificationManager.IMPORTANCE_LOW));
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("qwen-progress","Audiobook generation",NotificationManager.IMPORTANCE_LOW));
        session=new MediaSession(this,"Folio");
        session.setCallback(new MediaSession.Callback(){
            public void onPlay(){play();}
            public void onPause(){pause();}
            public void onStop(){pause();finishSession();}
            public void onSkipToNext(){seek(pos+1);}
            public void onSkipToPrevious(){seek(pos-1);}
        });
        engine=new TextToSpeech(this,status->main.post(()->{
            if(engine==null)return;
            if(status==TextToSpeech.SUCCESS){
                engine.setAudioAttributes(attrs);
                engine.setOnUtteranceProgressListener(listener);
                scanVoices();
            }
            phoneInitialized=true;
            if(!ready)error=Ui.s(R.string.ui_install_an_offline_voice_in_android);
            if(id!=null&&!loading&&!rendering()&&id.equals(prefs.getString(RENDER_BOOK,"")))recoverRender(id);
            if(voicesUpdated!=null)voicesUpdated.run();
            if(phonePending){phonePending=false;if(ready)play();else message(error);}
            refresh();
        }));

        String resume=prefs.getString(RENDER_BOOK,"");
        open(resume.isEmpty()?prefs.getString("last",SAMPLE):resume);
    }
    void scanVoices(){
        if(engine==null || (playing && speaker<0))return;
        ready=false;
        voices.clear();
        Set<Voice> all=engine.getVoices();
        if(all!=null) for(Voice v:all)
            if(!v.isNetworkConnectionRequired() && (v.getFeatures()==null ||
                !v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))) voices.add(v);
        voices.sort(Comparator.comparingInt((Voice v)->rank(v)).reversed().thenComparing(Voice::getName));
        for(Voice v:voices) if(engine.setVoice(v)==0){voice=v;ready=true;break;}
        error=ready?null:Ui.s(R.string.ui_install_an_offline_voice_in_android);
    }
    int rank(Voice v){
        Locale l=v.getLocale(), here=id!=null&&!language(id).isEmpty()?Locale.forLanguageTag(language(id)):Ui.preferred();
        return (v.getName().equals(prefs.getString("phone."+id,prefs.getString("voice","")))?100000:0)
            +(l.getLanguage().equals(here.getLanguage())?10000:0)
            +(l.getCountry().equals(here.getCountry())?1000:0)+v.getQuality();
    }
    void saveSettings(){
        if(id==null || archive!=null)return;
        SharedPreferences.Editor edit=prefs.edit().putInt("neuralVoice",speaker).putFloat("speed",speed)
            .putFloat("rate."+id,speed).putInt("speaker."+id,speaker);
        if(voice!=null && speaker<0)edit.putString("phone."+id,voice.getName()).putString("voice",voice.getName());
        edit.apply();
    }
    void checkpoint(boolean finished){
        if(id==null || lines.isEmpty())return;
        prefs.edit().putString("last",id).putInt(id,pos).putInt("count."+id,lines.size())
            .putBoolean("done."+id,finished).putLong("recent."+id,System.currentTimeMillis()).apply();
    }
    final ArrayDeque<String> playlist=new ArrayDeque<>();
    void playList(List<String> ids){
        if(ids.isEmpty()||making)return;
        open(ids.get(0),true);
        playlist.addAll(ids.subList(1,ids.size()));
    }
    void open(String key){open(key,false);}
    void open(String key,boolean startPlaying){
        playlist.clear();
        if(making)return;
        pause();
        finishSession();
        autoPlay=startPlaying;
        int token=++loadCount;
        loading=true;
        refresh();
        worker.execute(()->{
            try{
                Recording rec=key.startsWith(Recording.PREFIX)?new Recording(new File(recordings(),key)):null;
                int[] saved=rec==null?null:rec.indices();
                String source=rec==null?key:rec.book;
                BookReadCache.Book book=SAMPLE.equals(source)?BookReadCache.build(this,source,STORY,null):BookReadCache.load(this,source);
                if(rec==null&&language(source).isEmpty()&&!book.language.isEmpty())
                    prefs.edit().putString("lang."+source,book.language).apply();
                List<String> all=book.lines;
                PdfPageMap pages=book.pages;
                List<Chapters.Entry> index=new ArrayList<>();
                String signature=book.signature;
                List<String> parts=rec==null?all:new ArrayList<>();
                boolean sourceMatches=rec==null||new Recording(recordings(),source,rec.title,rec.voice,rec.speed,all.size(),signature).dir.equals(rec.dir);
                List<Chapters.Entry> sourceIndex=sourceMatches?book.chapters:Collections.emptyList();
                BibleVerses verses=sourceMatches?book.bible:BibleVerses.EMPTY;
                String identity=verses.active()?Recording.key(source,"",1,verses.speech(all)):"";
                if(rec==null){index.addAll(sourceIndex);}
                else{
                    boolean match=sourceMatches;
                    if(match)for(Chapters.Entry chapter:sourceIndex){
                        int at=Arrays.binarySearch(saved,chapter.position);
                        if(at>=0)index.add(chapter.book==null?
                            new Chapters.Entry(at,chapter.title,chapter.level,chapter.bible,chapter.character):
                            new Chapters.Entry(at,chapter.title,chapter.level,chapter.book));
                    }
                    for(int idx:saved)parts.add(match && idx<all.size()?all.get(idx):Ui.s(R.string.ui_saved_sentence)+(idx+1));
                }
                if(parts.isEmpty()) throw new IOException();
                main.post(()->{
                    if(token!=loadCount)return;
                    loading=false;offsetMs=0;savedPhonePlayback=false;
                    id=key;
                    archive=rec;order=saved;layout=signature;warned=false;
                    title=rec==null?books.getString(key,"The Lighthouse Keeper"):books.getString(source,rec.title)+" · "+VoiceStorage.display(rec.voice);
                    lines=parts;chapters=index;bible=verses;speechIdentity=identity;pdfPages=sourceMatches?pages:PdfPageMap.EMPTY;ambienceTimeline=AmbienceTimeline.empty(0);
                    pos=Math.min(parts.size()-1,prefs.getInt(key,0));
                    speed=prefs.getFloat("rate."+key,prefs.getFloat("speed",1f));
                    int previous=speaker;
                    int defaultVoice=defaultFor(key);
                    boolean manual=prefs.getBoolean("voice.manual."+key,prefs.getBoolean("manualSpeaker."+key,false));
                    int previousChoice=prefs.getInt("speaker."+key,defaultVoice);
                    speaker=manual||rec!=null?previousChoice:defaultVoice;
                    if(rec==null&&!manual&&!prefs.contains("cast.on."+key)&&!prefs.contains("qwen."+key)
                            &&!prefs.contains("defaultNaturalVoice")&&prefs.getBoolean("autoVoice",true)
                            &&bestModel(bookCode(key),false)==ModelVoices.QWEN){
                        prefs.edit().putBoolean("cast.on."+key,true).putBoolean("qwen."+key,true)
                            .putBoolean("qwen.single."+key,true).putString("cast.lang."+key,bookCode(key)).apply();
                    }
                    if(rec!=null){speaker=-2;speed=rec.speed;}
                    if(speaker==-1 && engine!=null)scanVoices();
                    if(speaker>=0 && previous!=speaker)neural.warm(speaker);
                    if(speaker<0 && previous>=0)neural.close();
                    saveSettings();
                    checkpoint(prefs.getBoolean("done."+key,false));
                    metadata();
                    refresh();
                    if(key.equals(prefs.getString(RENDER_BOOK,""))&&!rendering())recoverRender(key);
                    if(autoPlay){autoPlay=false;play();}
                    if(sourceMatches)ambienceWorker.execute(()->{
                        AmbienceTimeline cues=AmbienceTimeline.loadOrBuild(getFilesDir(),signature,all);
                        main.post(()->{if(token==loadCount){ambienceTimeline=cues;updateSoundscape();}});
                    });
                });
            }catch(Exception x){main.post(()->{
                if(token!=loadCount)return;
                loading=false;
                message(Ui.s(R.string.ui_could_not_open_this_document));
                if(key.equals(prefs.getString(RENDER_BOOK,""))){clearRenderResume();recoveringRender=false;if(!playing)stopForeground(STOP_FOREGROUND_REMOVE);}
                if(id==null && !SAMPLE.equals(key))open(SAMPLE);
                else refresh();
            });}
        });
    }
    boolean rendering(){return renderJob!=null;}
    String renderStatus(){
        QwenJob job=renderJob;
        if(job==null)return lastRenderStatus;
        return (job.canceled?"Stopping after this sentence · ":"Generating · ")+job.recording.title+" · "+job.completed+"/"+job.recording.total+" sentences · "+QwenJob.duration(job.bytes,job.recording.hz>0?job.recording.hz:24000)+" saved · "+Reader.mb(job.storedBytes)+" · "+job.estimate();
    }
    void promoteForeground(){
        if(Build.VERSION.SDK_INT>=29){
            int type=playing?android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK:0;
            if(rendering())type|=Build.VERSION.SDK_INT>=35?android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING:android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC;
            if(type==0)type=android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK;
            startForeground(1,notification(),type);
        }else startForeground(1,notification());
    }
    void startQwenRender(){if(studio())startRender(pos);}
    void startRender(){startRender(pos);}
    private boolean renderWork(Recording rec,int index,boolean silent){
        if(!rec.hasPart(index))return true;
        try{return (Build.VERSION.SDK_INT>=29&&rec.compressedFrames(rec.part(index))<0)
            ||(rec.isQwen()&&QwenAlignment.installed(this)&&!rec.timings(index).isFile()&&
                !silent);}
        catch(IOException e){return true;}
    }
    void startRender(int from){
        if(loading||making||choosing||lines.isEmpty()||archive!=null||id==null)return;
        if(rendering()){if(!renderJob.recording.dir.equals(edition().dir))message("Another audiobook is generating. Stop it first or let it finish.");return;}
        boolean phone=!castEnabled()&&speaker<0;
        if(castEnabled()&&!castReady()){if(studio()){if(!queueMissingCharacterVoices())message("Prepare Ultra Natural Voices first.");}else downloadCast(castLang());return;}
        if(!castEnabled()&&!phone&&!Neural.assetsReady(this,speaker)){DownloadWork.voice(this,speaker);message("Voice download queued. Tap Generate Audio once ready.");return;}
        if(phone&&(!ready||engine==null||voice==null||voice.isNetworkConnectionRequired())){message("Choose an installed offline device voice first.");return;}
        if(phone&&!language(id).isEmpty()&&!voice.getLocale().getLanguage().equals(language(id))){message("Choose an offline device voice in the book's language.");return;}
        Recording rec=edition();
        QwenJob job=new QwenJob(rec,castEnabled()?castPlan():null,from,speaker);
        List<String> sourceLines=new ArrayList<>(speechLines());
        String phoneName=phone?voice.getName():null,phoneEngine=phone?engine.getDefaultEngine():null;
        boolean resumePhone=phone&&playing;
        if(resumePhone)pause();
        renderJob=job;lastRenderStatus="";neural.backgroundQwen=rec.isQwen();
        try{
            if(!recoveringRender)startForegroundService(new Intent(this,Narrator.class).setAction("render-started"));
            promoteForeground();renderLock.acquire();recoveringRender=false;
            prefs.edit().putString(RENDER_BOOK,id).putString(RENDER_EDITION,rec.dir.getName()).putInt(RENDER_FROM,job.from).commit();
            getSystemService(NotificationManager.class).cancel(3);
        }catch(RuntimeException e){
            renderJob=null;neural.backgroundQwen=false;recoveringRender=false;clearRenderResume();if(renderLock.isHeld())renderLock.release();if(!playing)stopForeground(STOP_FOREGROUND_REMOVE);lastRenderStatus="Could not start background generation";message(lastRenderStatus);refresh();return;
        }
        updateGenerationNotice();main.removeCallbacks(generationNoticeTick);main.postDelayed(generationNoticeTick,4000);
        refresh();
        Thread renderThread=new Thread(()->{
            String failure=null;PhoneRender device=null;
            try{
                job.scan();
                boolean[] work=new boolean[rec.total];int pending=0;
                for(int i=0;i<rec.total;i++)if(renderWork(rec,i,rec.bibleAudio()&&sourceLines.get(i).isEmpty())){work[i]=true;pending++;}
                job.remainingWork=pending;main.post(()->renderProgress(job));
                for(int k=0;k<rec.total&&!job.canceled;k++){
                    int index=QwenJob.index(job.from,k,rec.total);
                    if(renderWork(rec,index,rec.bibleAudio()&&sourceLines.get(index).isEmpty())){
                        job.processing=index;main.post(()->{if(renderJob==job)renderProgress(job);});
                        long before=SystemClock.elapsedRealtime();
                        if(job.parts!=null)neural.generateCast(rec,index,
                            sourceLines.get(index).isEmpty()?Collections.emptyList():job.parts.get(index),
                            rec.speed,rec.isQwen()?sourceLines.get(index):null).get();
                        else if(!rec.hasPart(index)){
                            if(rec.bibleAudio()&&sourceLines.get(index).isEmpty())
                                rec.save(index,Recording.bibleSilence(),Recording.epoch);
                            else if(job.phone()){
                                if(device==null){device=new PhoneRender(this);device.prepare(phoneEngine,phoneName,()->job.canceled);}
                                device.generate(rec,index,sourceLines.get(index),()->job.canceled);
                            }else neural.generate(rec,index,sourceLines,job.speaker,rec.speed).get();
                        }
                        if(job.canceled)break;
                        if(!rec.isQwen()&&rec.hasPart(index)&&Build.VERSION.SDK_INT>=29)rec.optimize(index,Recording.epoch);
                        job.eta.sample(SystemClock.elapsedRealtime()-before,1);
                    }
                    if(!rec.hasPart(index))throw new IOException("Sentence "+(index+1)+" was not saved");
                    if(work[index])job.remainingWork=Math.max(0,job.remainingWork-1);
                    job.mark(index);
                    // Some standard voices generate adjacent sentences together.
                    if(index+1<rec.total&&rec.hasPart(index+1))job.mark(index+1);
                    job.processing=-1;main.post(()->renderProgress(job));
                }
                if(!job.canceled){job.scan();if(job.completed!=rec.total)throw new IOException("Audiobook is incomplete; resume generation.");}
            }catch(Exception|LinkageError e){failure=e.getCause()==null?e.toString():e.getCause().toString();}
            finally{if(device!=null)device.close();}
            String result=failure;main.post(()->finishRender(job,result));
        },"Folio background audiobook");
        renderThread.start();
        if(resumePhone)play();
    }
    long lastGenerationNotice;
    final Runnable generationNoticeTick=new Runnable(){public void run(){
        if(renderJob==null)return;updateGenerationNotice();main.postDelayed(this,4000);
    }};
    void updateGenerationNotice(){
        if(renderJob==null)return;
        lastGenerationNotice=SystemClock.elapsedRealtime();
        getSystemService(NotificationManager.class).notify(1,notification());
        if(playing)getSystemService(NotificationManager.class).notify(2,generationNotification(renderJob));
        else getSystemService(NotificationManager.class).cancel(2);
    }
    void renderProgress(QwenJob job){
        if(renderJob!=job)return;
        if(job.canceled||SystemClock.elapsedRealtime()-lastGenerationNotice>=1000)updateGenerationNotice();
        refresh();
    }
    Notification generationNotification(QwenJob job){
        int percent=(int)(100L*job.completed/Math.max(1,job.recording.total));
        String detail=job.completed+"/"+job.recording.total+" "+Ui.t("sentences saved")+" · "+AudioTimeline.clock(job.bytes*500/Math.max(1,job.recording.hz==0?24000:job.recording.hz))+" "+Ui.t("Audio saved");
        boolean sameEdition=!loading&&archive==null&&java.util.Objects.equals(id,job.recording.book)&&edition().dir.equals(job.recording.dir);
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,Reader.class),PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this,"qwen-progress").setSmallIcon(R.drawable.notification_folio)
            .setContentTitle((job.canceled?"Stopping":"Generating audiobook")+" · "+percent+"%")
            .setContentText(detail+" · "+job.estimate()).setSubText(job.recording.title)
            .setStyle(new Notification.DecoratedCustomViewStyle())
            .setCustomBigContentView(GenerationNotification.expanded(this,job,open,sameEdition))
            .setContentIntent(open).setOnlyAlertOnce(true).setOngoing(true)
            .setProgress(job.recording.total,job.completed,false)
            .addAction(R.drawable.notification_stop,"Stop generation",command("render-stop")).build();
    }
    void stopQwenRender(){
        clearRenderResume();
        if(renderJob==null){if(recoveringRender){recoveringRender=false;if(!playing){stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();}}return;}
        renderJob.canceled=true;renderProgress(renderJob);
    }
    void finishRender(QwenJob job,String error){
        if(renderJob!=job)return;
        main.removeCallbacks(generationNoticeTick);clearRenderResume();renderJob=null;neural.backgroundQwen=false;
        if(renderLock.isHeld())renderLock.release();
        lastRenderStatus=(job.canceled?"Generation stopped · ":error!=null?"Generation interrupted · ":"Audiobook generated · ")+job.recording.title+" · "+job.completed+"/"+job.recording.total+" sentences saved";
        if(error!=null&&!job.canceled)lastRenderStatus+=" · "+error;
        if(playing){promoteForeground();}else{sessionStarted=false;session.setActive(false);stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();}
        getSystemService(NotificationManager.class).cancel(2);
        getSystemService(NotificationManager.class).notify(3,new Notification.Builder(this,"qwen-progress").setSmallIcon(R.drawable.notification_folio).setContentTitle(job.canceled?"Generation stopped":error!=null?"Generation interrupted":"Audiobook ready").setContentText(lastRenderStatus).setStyle(new Notification.BigTextStyle().bigText(lastRenderStatus)).setAutoCancel(true).setContentIntent(PendingIntent.getActivity(this,0,new Intent(this,Reader.class),PendingIntent.FLAG_IMMUTABLE)).build());
        refresh();message(lastRenderStatus);
    }
    @Override public void onTimeout(int startId,int fgsType){
        if(translating()){pauseTranslation();finishTranslation("Android background time limit reached. Open Folio and choose the same languages to resume.");return;}
        main.removeCallbacks(generationNoticeTick);clearRenderResume();recoveringRender=false;
        if(renderJob!=null){
            QwenJob job=renderJob;job.canceled=true;renderJob=null;neural.backgroundQwen=false;
            if(renderLock.isHeld())renderLock.release();
            lastRenderStatus="Android background time limit reached · audio saved. Open Folio to resume.";
        }
        getSystemService(NotificationManager.class).cancel(2);
        pause();neural.stop();finishSession();stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();refresh();
    }
    void metadata(){
        session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE,title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST,"Folio").build());
        if(sessionStarted)getSystemService(NotificationManager.class).notify(1,notification());
    }
    PendingIntent command(String action){
        return PendingIntent.getService(this,0,new Intent(this,Narrator.class).setAction(action),PendingIntent.FLAG_IMMUTABLE);
    }
    Notification notification(){
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,Reader.class),PendingIntent.FLAG_IMMUTABLE);
        session.setSessionActivity(open);
        if(rendering()&&!playing)return generationNotification(renderJob);
        return new Notification.Builder(this,"read").setSmallIcon(R.drawable.notification_folio)
            .setContentTitle(title).setContentText((playing?Ui.s(R.string.ui_reading_278):Ui.s(R.string.ui_paused))+" · "+(archive==null?(studio()?studioLabel():castEnabled()?"Character cast":Ui.voice(speaker)):Ui.s(R.string.ui_saved_audio)))
            .setContentIntent(open).setDeleteIntent(command("stop")).setOnlyAlertOnce(true)
            .setSubText(rendering()?renderStatus():null)
            .addAction(R.drawable.notification_previous,Ui.s(R.string.ui_previous),command("previous"))
            .addAction(playing?R.drawable.notification_pause:R.drawable.notification_play,
                playing?Ui.s(R.string.ui_pause):Ui.s(R.string.ui_play),command(playing?"pause":"play"))
            .addAction(R.drawable.notification_next,Ui.s(R.string.ui_next),command("next"))
            .addAction(R.drawable.notification_stop,Ui.s(R.string.ui_stop),command("stop"))
            .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0,1,2))
            .setOngoing(playing||rendering()).build();
    }
    private boolean narratorDownloading;
    private void downloadNarrator(){
        if(narratorDownloading){message("Preparing natural voice…");return;}
        final int selected=speaker;
        narratorDownloading=true;
        message("Downloading "+Neural.name(selected)+" for offline narration…");
        new Thread(()->{
            try{
                VoicePacks.download(getNoBackupFilesDir(),selected,p->{});
                main.post(()->{narratorDownloading=false;refresh();message(Neural.name(selected)+" is ready. Tap Play.");});
            }catch(Exception e){
                main.post(()->{narratorDownloading=false;refresh();message(VoicePacks.failure(e));});
            }
        },"Folio narrator download").start();
    }
    void play(){
        if(choosing||making||playing||loading||lines.isEmpty())return;
        if(castEnabled()&&!castReady()){
            if(studio()){if(!queueMissingCharacterVoices())message("Prepare Ultra Natural Voices from the Voice menu first.");}else downloadCast(castLang());return;
        }
        if(!castEnabled() && speaker==-1 && ready && !language(id).isEmpty() && (voice==null || !voice.getLocale().getLanguage().equals(language(id)))){
            message(Ui.s(R.string.ui_select_a_phone_voice_in)+Ui.language(language(id))+Ui.s(R.string.ui_first));return;
        }
        if(!castEnabled() && speaker==-1 && !ready){
            phonePending=error==null;message(phonePending?Ui.s(R.string.ui_preparing_offline_voices):error);return;
        }
        if(!castEnabled() && !VoicePacks.installed(getNoBackupFilesDir(),speaker)){
            if(prefs.getBoolean("autoVoice",true)&&PremiumVoice.is(speaker))downloadNarrator();
            else message(Ui.s(R.string.ui_open_voice_to_download_this_voice_ag));
            return;
        }
        main.removeCallbacks(expire);
        try{
            startForegroundService(new Intent(this,Narrator.class).setAction("started"));
        }catch(IllegalStateException e){
            message(Ui.s(R.string.ui_open_folio_to_resume_playback));return;
        }
        playbackFailure="";playing=true;sessionStarted=true;
        session.setActive(true);
        state();
        promoteForeground();
        if(audio.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){
            pause();message(Ui.s(R.string.ui_audio_is_currently_in_use));return;
        }
        prefs.edit().putBoolean("active",true).apply();
        checkpoint(false);
        if(studio()&&!rendering())startQwenRender();
        speak();
    }
    public int onStartCommand(Intent i,int flags,int startId){
        if(i==null&&!rendering()&&!prefs.getString(RENDER_BOOK,"").isEmpty()){
            recoveringRender=true;
            if(Build.VERSION.SDK_INT>=29)startForeground(1,new Notification.Builder(this,"qwen-progress").setSmallIcon(R.drawable.notification_folio).setContentTitle("Restoring audiobook generation").setOngoing(true).addAction(R.drawable.notification_stop,"Stop generation",command("render-stop")).build(),Build.VERSION.SDK_INT>=35?android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING:android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            else startForeground(1,new Notification.Builder(this,"qwen-progress").setSmallIcon(R.drawable.notification_folio).setContentTitle("Restoring audiobook generation").setOngoing(true).build());
            return START_STICKY;
        }
        if(i==null && !prefs.getBoolean("active",false)&&!rendering()){stopSelf();return START_NOT_STICKY;}
        String action=i==null?"resume":i.getAction();
        if("translation-started".equals(action))return START_NOT_STICKY;
        if("translation-stop".equals(action)){pauseTranslation();return START_NOT_STICKY;}
        if(translating())return START_NOT_STICKY;
        if("render-started".equals(action))return rendering()?START_STICKY:START_NOT_STICKY;
        if("render-stop".equals(action)){stopQwenRender();return playing?START_STICKY:START_NOT_STICKY;}
        if("stop".equals(action)){pause();finishSession();if(!rendering())stopSelf();return START_NOT_STICKY;}
        if("pause".equals(action))pause();
        if("resume".equals(action) || "play".equals(action)){
            if(loading)autoPlay=true;else play();
        }
        if("previous".equals(action))seek(pos-1);
        if("next".equals(action))seek(pos+1);
        if(!sessionStarted && !autoPlay && !phonePending&&!rendering())stopSelf(startId);
        return playing||autoPlay||rendering()||recoveringRender?START_STICKY:START_NOT_STICKY;
    }
    public void onTaskRemoved(Intent root){
        if(translating()){super.onTaskRemoved(root);return;} // No automatic restart; the active foreground job keeps running.
        if(playing)checkpoint(false);
        if(rendering()){promoteForeground();renderProgress(renderJob);}
        super.onTaskRemoved(root);
    }
    void finishSession(){
        main.removeCallbacks(expire);
        if(translating())return;
        if(rendering()){sessionStarted=false;session.setActive(false);promoteForeground();return;}
        if(!sessionStarted)return;
        sessionStarted=false;
        session.setActive(false);
        stopForeground(STOP_FOREGROUND_REMOVE);
        getSystemService(NotificationManager.class).cancel(1);
        stopSelf();
    }
    void state(){
        session.setPlaybackState(new PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY_PAUSE|PlaybackState.ACTION_PLAY|
            PlaybackState.ACTION_PAUSE|PlaybackState.ACTION_SKIP_TO_NEXT|PlaybackState.ACTION_SKIP_TO_PREVIOUS)
            .setState(playing?PlaybackState.STATE_PLAYING:PlaybackState.STATE_PAUSED,PlaybackState.PLAYBACK_POSITION_UNKNOWN,speed).build());
    }
    void pause(){
        if(soundscape!=null)soundscape.stop();
        phonePending=autoPlay=false;
        if(!making)capture=null;
        revision++;
        start=end=0;
        if(playing){
            offsetMs=phoneSpeech()?0:neural.elapsedMs;
            playing=false;
            prefs.edit().putBoolean("active",false).apply();
            neural.stop();
            if(engine!=null)engine.stop();
            if(lock.isHeld())lock.release();
            audio.abandonAudioFocusRequest(focus);
            state();
            checkpoint(false);
            if(rendering()){promoteForeground();renderProgress(renderJob);}
            else{
                stopForeground(STOP_FOREGROUND_DETACH);
                getSystemService(NotificationManager.class).notify(1,notification());
                main.postDelayed(expire,20*60*1000L);
            }
        }
        refresh();
    }
    long offsetMs,phoneStarted;
    boolean phoneSpeech(){return archive==null&&!castEnabled()&&speaker<0&&!savedPhonePlayback;}
    long elapsedMs(){
        if(!playing)return offsetMs;
        if(phoneSpeech())return phoneStarted==0?0:SystemClock.elapsedRealtime()-phoneStarted;
        return neural.elapsedMs;
    }
    void seek(int index){seek(index,0);}
    void seek(int index,long offset){
        if(lines.isEmpty()||loading||making)return;
        offsetMs=offset;pos=Math.max(0,Math.min(index,lines.size()-1));
        start=end=0;
        checkpoint(false);
        if(playing){if(soundscape!=null)soundscape.stop();speak();} else refresh();
    }
    void speak(){
        lock.acquire(300000L);
        if(engine!=null)engine.setSpeechRate(speed);
        String token="read"+(++revision);
        Recording rec=archive==null?edition():archive;
        boolean phone=archive==null&&!castEnabled()&&speaker<0;
        final java.util.function.BooleanSupplier growing=()->{
            QwenJob j=renderJob;return j!=null&&j.phone()&&!j.canceled&&j.recording.dir.equals(rec.dir);
        };
        final boolean styledPhone=phone&&VoiceStyle.fromRecording(rec.voice)!=0;
        savedPhonePlayback=phone&&(styledPhone||growing.getAsBoolean()||rec.hasPart(pos));
        if(phone){
            if(savedPhonePlayback){if(engine!=null)engine.stop();capture=null;}
            else neural.stop();
        }
        if(archive!=null||castEnabled()||speaker>=0||savedPhonePlayback){
            neural.readBook(rec,archive==null?null:order,offsetMs,pos,speechLines(),castEnabled()?castPlan():null,speaker,speed,index->{
                if(!playing||!("read"+revision).equals(token))return;
                if(index!=pos){
                    if(afterSentence||(sleepAt>0&&SystemClock.elapsedRealtime()>=sleepAt)){
                        afterSentence=false;timer(0);pause();seek(index);return;
                    }
                    pos=index;offsetMs=0;start=end=0;checkpoint(false);
                    lock.acquire(300000L);
                }
                updateSoundscape();
                refresh();
            },(sentence,a,b)->{if(playing&&("read"+revision).equals(token)&&pos==sentence){start=a;end=b;refresh();}},()->listener.onDone(token),()->{
                // If a canceled render leaves a gap, continue with live device speech.
                if(phone&&!styledPhone&&playing&&("read"+revision).equals(token)&&!growing.getAsBoolean()&&!rec.hasPart(pos)){offsetMs=0;speak();}
                else listener.onError(token);
            },this::saveWarning,growing,styledPhone&&engine!=null?engine.getDefaultEngine():null,styledPhone&&voice!=null?voice.getName():null);
        }else{
            phoneStarted=0;
            String text=speechLines().get(pos);
            if(text.isEmpty()){
                capture=null;
                listener.onDone(token);
            }else{
                capture=new PhoneAudio(token,rec,pos);
                if(engine.speak(text,TextToSpeech.QUEUE_FLUSH,null,token)!=0)listener.onError(token);
            }
        }
        refresh();
    }
    final UtteranceProgressListener listener=new UtteranceProgressListener(){
        boolean current(String token){return playing && ("read"+revision).equals(token);}
        public void onStart(String token){main.post(()->{if(current(token)){phoneStarted=SystemClock.elapsedRealtime();updateSoundscape();}if(token!=null&&token.equals(previewToken)&&previewStarted!=null)previewStarted.run();});}
        public void onBeginSynthesis(String token,int hz,int format,int channels){
            PhoneAudio data=capture;
            if(data!=null && data.token.equals(token))data.begin(hz,format,channels);
        }
        public void onAudioAvailable(String token,byte[] bytes){
            PhoneAudio data=capture;
            if(data!=null && data.token.equals(token))data.chunk(bytes);
        }
        void complete(String token,boolean ok){
            PhoneAudio data=capture;
            if(data!=null && data.token.equals(token)){
                data.success=ok;
                data.done.countDown();
                if(ok && token.startsWith("read"))savePhone(data);
            }
        }
        public void onRangeStart(String token,int a,int b,int frame){
            PhoneAudio data=capture;if(data!=null&&data.token.equals(token))data.range(a,b,frame);
            main.post(()->{if(current(token)){start=a;end=b;refresh();}});
        }
        void finishPreview(String token){
            if(token!=null && token.equals(previewToken) && previewFinished!=null)previewFinished.run();
        }
        public void onDone(String token){
            complete(token,true);
            main.post(()->{
                finishPreview(token);
                if(!current(token))return;
                if(afterSentence || (sleepAt>0 && SystemClock.elapsedRealtime()>=sleepAt)){
                    afterSentence=false;timer(0);pause();if(pos+1<lines.size())seek(pos+1);
                    return;
                }
                if(pos+1<lines.size())seek(pos+1);
                else if(prefs.getBoolean("repeat",false))seek(0);
                else {timer(0);pause();finishSession();offsetMs=0;pos=0;checkpoint(true);refresh();
                    playlist.removeIf(key->!books.contains(key));
                    if(!playlist.isEmpty())playList(new ArrayList<>(playlist));
                    else message(Ui.s(R.string.ui_finished_reading));}
            });
        }
        public void onError(String token){
            complete(token,false);
            main.post(()->{
                if(token!=null&&token.equals(previewToken)&&previewError!=null)previewError.run();else finishPreview(token);
                if(current(token)){playbackFailure="Voice unavailable";pause();message(Ui.s(R.string.ui_playback_failed_try_a_phone_voice_or));}
            });
        }
    };
    public void onDestroy(){
        if(translating()){translationCancel.run();translatingCleanup();}
        main.removeCallbacks(sleep);main.removeCallbacks(generationNoticeTick);
        loadCount++;
        ambienceWorker.shutdownNow();
        update=null;
        if(renderJob!=null){renderJob.canceled=true;renderJob=null;}
        neural.backgroundQwen=false;
        if(renderLock.isHeld())renderLock.release();
        pause();
        finishSession();
        if(soundscape!=null)soundscape.close();
        neural.close();
        unregisterReceiver(noisy);
        session.release();
        engine.shutdown();
        engine=null;
        worker.shutdown();
        super.onDestroy();
    }
}

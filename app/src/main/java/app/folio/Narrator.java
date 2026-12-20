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
    void updateSoundscape(){if(soundscape!=null){String cue=archive!=null&&order!=null&&pos<order.length?archive.scene(order[pos]):growingBook()?audiobook.recording.scene(pos):null;soundscape.update(lines,pos,playing&&!neural.waiting,cue);}}
    int speaker;
    Runnable previewFinished,voicesUpdated;
    String previewToken;
    boolean choosing,making,warned;
    volatile AudiobookRender audiobook;
    boolean growingBook(){return audiobook!=null&&id!=null&&id.equals(audiobook.recording.book)&&archive==null;}
    boolean startAudiobook(){
        if(making||loading||choosing||id==null||archive!=null||lines.isEmpty())return false;
        if(!castEnabled()&&speaker<0&&(!ready||engine==null||voice==null)){message(Ui.s(R.string.ui_select_a_working_offline_voice_first));return false;}
        if(castEnabled()&&!castReady()){downloadCast(castLang());message("Download the character voices first, then tap Generate audiobook.");return false;}
        if(!castEnabled()&&speaker>=0&&!Neural.assetsReady(this,speaker)){DownloadWork.voice(this,speaker);message("Voice download queued. Once ready, tap Generate audiobook again.");return false;}
        AudiobookRender render=new AudiobookRender(this);
        audiobook=render;
        if(!beginJob("Generating audiobook · "+title,render::cancel)){audiobook=null;refresh();return false;}
        try{worker.execute(render::run);return true;}
        catch(java.util.concurrent.RejectedExecutionException e){audiobook=null;endJob("Could not start generation. Reopen Folio and retry.");return false;}
    }
    boolean startDemoRender(Recording rec,List<List<Cast.Part>> cast,boolean previous){
        if(making||cast.isEmpty())return false;
        AudiobookRender render=new AudiobookRender(this,rec,cast,previous);audiobook=render;
        if(!beginJob("Generating voice demo",render::cancel)){audiobook=null;refresh();return false;}
        try{worker.execute(render::run);return true;}catch(java.util.concurrent.RejectedExecutionException e){audiobook=null;endJob("Could not start demo");return false;}
    }
    String jobTitle="",jobStatus="";
    int jobPercent=-1;
    private Runnable jobCancel;
    private boolean jobExpired,destroyed;
    private PowerManager.WakeLock jobLock;
    private long lastJobNotification;
    private static final int JOB_NOTIFICATION=7;
    boolean beginJob(String title,Runnable cancel){
        if(making||destroyed||PackRemoval.inProgress)return false;
        pause();main.removeCallbacks(expire);
        jobTitle=title;jobStatus="Preparing…";jobPercent=-1;jobCancel=cancel;lastJobNotification=0;jobExpired=false;making=true;
        try{
            getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("folio_processing","Folio background tasks",NotificationManager.IMPORTANCE_LOW));
            startForegroundService(new Intent(this,Narrator.class).setAction("background-job"));
            if(Build.VERSION.SDK_INT>=29)startForeground(JOB_NOTIFICATION,jobNotification(),android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            else startForeground(JOB_NOTIFICATION,jobNotification());
            sessionStarted=false;session.setActive(false);getSystemService(NotificationManager.class).cancel(1);
            jobLock=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"Folio:processing");
            jobLock.setReferenceCounted(false);jobLock.acquire(6*60*60*1000L);
            refresh();return true;
        }catch(RuntimeException e){endJob("Could not start background task. Open Folio and retry.");return false;}
    }
    private Notification jobNotification(){
        PendingIntent open=PendingIntent.getActivity(this,7,new Intent(this,Reader.class).setAction("app.folio.PROCESSING").addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this,"folio_processing").setSmallIcon(R.drawable.notification_folio).setContentTitle(jobTitle).setContentText(jobStatus).setContentIntent(open).setOnlyAlertOnce(true).setOngoing(true).setProgress(100,Math.max(0,jobPercent),jobPercent<0).addAction(R.drawable.notification_stop,"Pause",command("pause-job")).build();
    }
    void jobProgress(String status,int percent){
        if(!making||jobExpired||destroyed)return;jobStatus=status;jobPercent=percent;
        long now=SystemClock.elapsedRealtime();if(now-lastJobNotification>=1000||percent==100){lastJobNotification=now;getSystemService(NotificationManager.class).notify(JOB_NOTIFICATION,jobNotification());refresh();}
    }
    void cancelBackgroundJob(){if(jobCancel!=null){jobCancel.run();jobStatus="Pausing · saving progress…";refresh();}}
    void endJob(String result){
        if(destroyed||!making)return;
        making=false;jobCancel=null;jobExpired=false;
        if(jobLock!=null&&jobLock.isHeld())jobLock.release();jobLock=null;
        if(playing){
            try{if(Build.VERSION.SDK_INT>=29)startForeground(1,notification(),android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);else startForeground(1,notification());}catch(RuntimeException e){pause();stopForeground(STOP_FOREGROUND_REMOVE);}
        }else stopForeground(STOP_FOREGROUND_REMOVE);
        getSystemService(NotificationManager.class).cancel(JOB_NOTIFICATION);
        if(result!=null&&!result.isEmpty()){
            PendingIntent open=PendingIntent.getActivity(this,7,new Intent(this,Reader.class).setAction("app.folio.PROCESSING").addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            getSystemService(NotificationManager.class).notify(JOB_NOTIFICATION,new Notification.Builder(this,"folio_processing").setSmallIcon(R.drawable.notification_folio).setContentTitle(jobTitle).setContentText(result).setStyle(new Notification.BigTextStyle().bigText(result)).setContentIntent(open).setAutoCancel(true).build());
        }
        jobTitle="";jobStatus="";jobPercent=-1;if(!playing){sessionStarted=false;session.setActive(false);getSystemService(NotificationManager.class).cancel(1);stopSelf();}refresh();
        if(result!=null&&!result.isEmpty())message(result);
    }
    @Override public void onTimeout(int startId,int fgsType){if(making){jobExpired=true;cancelBackgroundJob();if(jobLock!=null&&jobLock.isHeld())jobLock.release();jobLock=null;if(playing)pause();stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();}else{pause();finishSession();stopSelf();}}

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
    int defaultFor(String key){
        int preferred=defaultSpeaker();
        String lang=language(key);
        return lang.isEmpty()||Locale.forLanguageTag(lang).getLanguage().equals(voiceLanguage(preferred))?
            preferred:SetupRules.narrator(Locale.forLanguageTag(lang));
    }
    void setDefaultSpeaker(int value){
        if(making){message("Finish or pause generation before changing the default voice.");return;}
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
    boolean pocketCastDemo(){return Cast.ES.equals(id)&&"es".equals(castLang());}
    List<List<Cast.Part>> castPlan(){
        String lang=castLang();
        if(plannedLines!=lines||!lang.equals(plannedLang)){castParts=Cast.plan(lines,lang,pocketCastDemo());plannedLang=lang;plannedLines=lines;}
        return castParts;
    }
    boolean castReady(){
        for(int voice:Cast.packs(castLang(),pocketCastDemo()))if(!VoicePacks.installed(getNoBackupFilesDir(),voice))return false;
        return true;
    }
    void setCast(boolean enabled,String lang){
        if(id==null||archive!=null||making)return;
        pause();prefs.edit().putBoolean("cast.on."+id,enabled).putString("cast.lang."+id,lang).apply();
        refresh();
    }
    void downloadCast(String lang){
        if(castDownloading)return;
        LinkedHashSet<Integer> ids=new LinkedHashSet<>();
        if(!"es".equals(lang))for(int v:Cast.packs("en"))ids.add(v);
        if(!"en".equals(lang))for(int v:Cast.packs("es",pocketCastDemo()))ids.add(v);
        for(int voice:ids)DownloadWork.voice(this,voice);
        castDownloading=true;castStatus="Voice downloads queued";refresh();
        final androidx.work.WorkManager manager=androidx.work.WorkManager.getInstance(this);
        final long deadline=SystemClock.elapsedRealtime()+24*60*60*1000L;
        main.postDelayed(new Runnable(){public void run(){
            if(!castDownloading)return;
            int ready=0;for(int voice:ids)if(Neural.assetsReady(Narrator.this,voice))ready++;
            if(ready==ids.size()){castDownloading=false;castStatus="";refresh();message("Character voices ready. Tap Play.");return;}
            castStatus="Voice packs "+ready+"/"+ids.size()+" ready · Downloads";refresh();
            if(SystemClock.elapsedRealtime()>=deadline){castDownloading=false;refresh();return;}
            com.google.common.util.concurrent.ListenableFuture<java.util.List<androidx.work.WorkInfo>> f=manager.getWorkInfosByTag(DownloadWork.TAG);
            f.addListener(()->{try{
                boolean pending=false;for(androidx.work.WorkInfo info:f.get())if(!info.getState().isFinished())for(int voice:ids)if(info.getTags().contains(DownloadWork.ITEM+DownloadWork.voiceKey(voice)))pending=true;
                if(pending)main.postDelayed(this,1000);else{castDownloading=false;refresh();}
            }catch(Exception e){castDownloading=false;refresh();}},main::post);
        }},1000);
    }
    void installCastDemos(){
        String[] keys={Cast.EN,Cast.ES}, texts={Cast.EN_TEXT,Cast.ES_TEXT}, titles={"The Lighthouse · Voice demo","El faro · Demostración de voces"};
        for(int i=0;i<keys.length;i++){
            if(!new File(getFilesDir(),keys[i]).exists())try(FileOutputStream out=openFileOutput(keys[i],MODE_PRIVATE)){
                out.write(texts[i].getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }catch(IOException ex){continue;}
            if(!books.contains(keys[i]))books.edit().putString(keys[i],titles[i]).apply();
        }
    }
    String audioGroup(String book){return TranslationJob.group(family(book),language(book));}
    Recording edition(){
        String name=castEnabled()?("es".equals(castLang())?(pocketCastDemo()?"Character cast v6 Pocket Spanish (Mara) · ":"Character cast v5 Compact Spanish · "):"Character cast v3 · ")+castLang():speaker>=0?Neural.name(speaker):voice==null?"Phone":voice.getName();
        if(castEnabled()?"es".equals(castLang()):Neural.spanish(speaker))
            name+=VoiceSmooth.suffix(prefs.getInt("spanish.smoothing",1))+VoiceExpression.suffix(prefs.getInt("spanish.expression",2));
        if(castEnabled()?"es".equals(castLang()):Neural.spanish(speaker))name+=" · Narration v4";
        return new Recording(recordings(),id,title,name,speed,lines.size(),layout).withText(lines);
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
            try{data.recording.save(data.index,data.clip(),data.ticket);}
            catch(IOException e){main.post(this::saveWarning);}
        });
    }
    float speed;
    MediaSession session;
    AudioManager audio;
    AudioFocusRequest focus;
    PowerManager.WakeLock lock;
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
        neural=new Neural(this,main);
        speaker=prefs.getInt("neuralVoice",Ui.preferredVoice());
        if(speaker>=0 && VoicePacks.installed(getNoBackupFilesDir(),speaker))neural.warm(speaker);
        speed=prefs.getFloat("speed",1f);
        audio=getSystemService(AudioManager.class);
        lock=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"Folio:reading");
        lock.setReferenceCounted(false);
        AudioAttributes attrs=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
        focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attrs)
            .setOnAudioFocusChangeListener(change->{if(change<0){pause();if(previewFinished!=null)previewFinished.run();}},main).build();
        registerReceiver(noisy,new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("read",Ui.s(R.string.ui_narration),NotificationManager.IMPORTANCE_LOW));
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
            if(!ready)error=Ui.s(R.string.ui_install_an_offline_voice_in_android);
            if(voicesUpdated!=null)voicesUpdated.run();
            if(phonePending){phonePending=false;if(ready)play();else message(error);}
            refresh();
        }));
        installCastDemos();
        open(prefs.getString("last",SAMPLE));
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
    void open(String key){open(key,false);}
    void open(String key,boolean startPlaying){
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
                String text=SAMPLE.equals(source)?STORY:new File(getFilesDir(),source).isFile()?
                    Documents.read(openFileInput(source),Documents.MAX*4):"";
                if(rec==null && language(source).isEmpty() && text.length()>100){
                    String detected=BookLanguage.detect(text);
                    if(!detected.isEmpty())prefs.edit().putString("lang."+source,detected).apply();
                }
                List<String> all=Passages.split(text);
                List<Chapters.Entry> index=rec==null?Chapters.scan(text,all):Collections.emptyList();
                String signature=Recording.key(source,"",1,all);
                List<String> parts=new ArrayList<>();
                if(rec==null)parts.addAll(all);
                else{
                    boolean match=new Recording(recordings(),source,rec.title,rec.voice,rec.speed,all.size(),signature).dir.equals(rec.dir);
                    for(int idx:saved)parts.add(match && idx<all.size()?all.get(idx):Ui.s(R.string.ui_saved_sentence)+(idx+1));
                }
                if(parts.isEmpty()) throw new IOException();
                main.post(()->{
                    if(token!=loadCount)return;
                    loading=false;
                    id=key;
                    archive=rec;order=saved;layout=signature;warned=false;
                    title=rec==null?books.getString(key,"The Lighthouse Keeper"):books.getString(source,rec.title)+" · "+rec.voice;
                    lines=parts;chapters=index;
                    pos=Math.min(parts.size()-1,prefs.getInt(key,0));
                    speed=prefs.getFloat("rate."+key,prefs.getFloat("speed",1f));
                    int previous=speaker;
                    int defaultVoice=defaultFor(key);
                    boolean manual=prefs.getBoolean("voice.manual."+key,prefs.getBoolean("manualSpeaker."+key,false));
                    int previousChoice=prefs.getInt("speaker."+key,defaultVoice);
                    speaker=manual||rec!=null?previousChoice:defaultVoice;
                    if(rec!=null){speaker=-2;speed=rec.speed;}
                    if(speaker==-1 && engine!=null)scanVoices();
                    if(speaker>=0 && previous!=speaker)neural.warm(speaker);
                    if(speaker<0 && previous>=0)neural.close();
                    saveSettings();
                    checkpoint(prefs.getBoolean("done."+key,false));
                    metadata();
                    refresh();
                    if(autoPlay){autoPlay=false;play();}
                });
            }catch(Exception x){main.post(()->{
                if(token!=loadCount)return;
                loading=false;
                message(Ui.s(R.string.ui_could_not_open_this_document));
                if(id==null && !SAMPLE.equals(key))open(SAMPLE);
                else refresh();
            });}
        });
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
        return new Notification.Builder(this,"read").setSmallIcon(R.drawable.notification_folio)
            .setContentTitle(title).setContentText((playing?Ui.s(R.string.ui_reading_278):Ui.s(R.string.ui_paused))+" · "+(archive==null?(castEnabled()?"Character cast":Ui.voice(speaker)):Ui.s(R.string.ui_saved_audio)))
            .setContentIntent(open).setDeleteIntent(command("stop")).setOnlyAlertOnce(true)
            .addAction(R.drawable.notification_previous,Ui.s(R.string.ui_previous),command("previous"))
            .addAction(playing?R.drawable.notification_pause:R.drawable.notification_play,
                playing?Ui.s(R.string.ui_pause):Ui.s(R.string.ui_play),command(playing?"pause":"play"))
            .addAction(R.drawable.notification_next,Ui.s(R.string.ui_next),command("next"))
            .addAction(R.drawable.notification_stop,Ui.s(R.string.ui_stop),command("stop"))
            .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0,1,2))
            .setOngoing(playing).build();
    }
    private boolean narratorDownloading;
    private void downloadNarrator(){
        if(narratorDownloading){message("Preparing natural voice…");return;}
        DownloadWork.voice(this,speaker);
        message("Voice download queued. Check Downloads for progress.");
    }
    void play(){
        if(destroyed||jobExpired||PackRemoval.inProgress||choosing||(making&&!growingBook())||playing||loading||lines.isEmpty())return;
        if(castEnabled()&&!castReady()){downloadCast(castLang());return;}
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
        if(Build.VERSION.SDK_INT>=29)startForeground(1,notification(),android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK|(making?android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC:0));
        else startForeground(1,notification());
        if(making)getSystemService(NotificationManager.class).notify(JOB_NOTIFICATION,jobNotification());
        if(audio.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){
            pause();message(Ui.s(R.string.ui_audio_is_currently_in_use));return;
        }
        prefs.edit().putBoolean("active",true).apply();
        checkpoint(false);
        speak();
    }
    public int onStartCommand(Intent i,int flags,int startId){
        if(i!=null && "background-job".equals(i.getAction())){if(!making&&!sessionStarted)stopSelf(startId);return START_NOT_STICKY;}
        if(i!=null && "pause-job".equals(i.getAction())){cancelBackgroundJob();return START_NOT_STICKY;}
        if(making&&!growingBook())return START_NOT_STICKY;
        if(i==null && !prefs.getBoolean("active",false)){stopSelf();return START_NOT_STICKY;}
        String action=i==null?"resume":i.getAction();
        if("stop".equals(action)){pause();if(!making){finishSession();stopSelf();}return START_NOT_STICKY;}
        if("pause".equals(action))pause();
        if("resume".equals(action) || "play".equals(action)){
            if(loading)autoPlay=true;else play();
        }
        if("previous".equals(action))seek(pos-1);
        if("next".equals(action))seek(pos+1);
        if(!making&&!sessionStarted && !autoPlay && !phonePending)stopSelf(startId);
        return playing||autoPlay?START_STICKY:START_NOT_STICKY;
    }
    public void onTaskRemoved(Intent root){
        if(playing)checkpoint(false);
        super.onTaskRemoved(root);
    }
    void finishSession(){
        main.removeCallbacks(expire);
        if(making||!sessionStarted)return;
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
            playing=false;
            prefs.edit().putBoolean("active",false).apply();
            neural.stop();
            if(engine!=null&&!making)engine.stop();
            if(lock.isHeld())lock.release();
            audio.abandonAudioFocusRequest(focus);
            state();
            checkpoint(false);
            if(making){if(!jobExpired&&!destroyed){if(Build.VERSION.SDK_INT>=29)startForeground(JOB_NOTIFICATION,jobNotification(),android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);else startForeground(JOB_NOTIFICATION,jobNotification());}getSystemService(NotificationManager.class).cancel(1);}
            else{stopForeground(STOP_FOREGROUND_DETACH);getSystemService(NotificationManager.class).notify(1,notification());main.postDelayed(expire,20*60*1000L);}
        }
        refresh();
    }
    void seek(int index){
        if(lines.isEmpty()||loading||(making&&!growingBook()))return;
        pos=Math.max(0,Math.min(index,lines.size()-1));
        start=end=0;
        checkpoint(false);
        if(playing)speak(); else refresh();
    }
    void speak(){
        if(growingBook()&&soundscape!=null&&!audiobook.recording.hasAudio(pos))soundscape.stop();
        lock.acquire(300000L);
        if(engine!=null&&!making)engine.setSpeechRate(speed);
        String token="read"+(++revision);
        Recording rec=archive==null?edition():archive;
        if(growingBook()){
            AudiobookRender job=audiobook;
            neural.readGrowing(job.recording,lines,pos,()->audiobook==job&&!job.canceled,index->{
                if(!playing||!("read"+revision).equals(token))return;
                if(index!=pos){if(afterSentence||(sleepAt>0&&SystemClock.elapsedRealtime()>=sleepAt)){afterSentence=false;timer(0);pause();seek(index);return;}pos=index;start=end=0;checkpoint(false);updateSoundscape();lock.acquire(300000L);}updateSoundscape();refresh();
            },(index,timing,sample)->highlight(token,index,timing,sample),()->listener.onDone(token),()->{if(playing&&("read"+revision).equals(token)){pause();message("Playback reached the end of saved audio. Resume generation to continue.");}});
        }else if(archive==null&&(castEnabled()||speaker>=0)){
            neural.readBook(rec,pos,lines,castEnabled()?castPlan():null,speaker,speed,index->{
                if(!playing||!("read"+revision).equals(token))return;
                if(index!=pos){
                    if(afterSentence||(sleepAt>0&&SystemClock.elapsedRealtime()>=sleepAt)){
                        afterSentence=false;timer(0);pause();seek(index);return;
                    }
                    pos=index;start=end=0;checkpoint(false);updateSoundscape();
                    lock.acquire(300000L);
                }
                updateSoundscape();refresh();
            },(index,timing,sample)->highlight(token,index,timing,sample),()->listener.onDone(token),()->listener.onError(token),this::saveWarning);
        }else if(archive!=null || speaker>=0){
            neural.speak(rec,archive==null?pos:order[pos],archive!=null,lines.get(pos),
                archive==null && pos+1<lines.size()?lines.get(pos+1):null,speaker,speed,
                ()->{updateSoundscape();refresh();},(index,timing,sample)->highlight(token,pos,timing,sample),()->listener.onDone(token),()->listener.onError(token),this::saveWarning);
        }else{
            capture=new PhoneAudio(token,rec,pos);
            if(engine.speak(lines.get(pos),TextToSpeech.QUEUE_FLUSH,null,token)!=0)listener.onError(token);
        }
        refresh();
    }
    void highlight(String token,int index,SpeechTiming timing,int sample){
        if(!playing||!("read"+revision).equals(token)||index!=pos||index<0||index>=lines.size())return;
        int word=timing.word(sample);if(word<0)return;
        int a=timing.starts[word],b=timing.ends[word];if(b>lines.get(index).length())return;
        if(start!=a||end!=b){start=a;end=b;refresh();}
    }
    final UtteranceProgressListener listener=new UtteranceProgressListener(){
        boolean current(String token){return playing && ("read"+revision).equals(token);}
        public void onStart(String token){main.post(()->{if(current(token))updateSoundscape();});}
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
                else {timer(0);pause();finishSession();pos=0;checkpoint(true);refresh();message(Ui.s(R.string.ui_finished_reading));}
            });
        }
        public void onError(String token){
            complete(token,false);
            main.post(()->{
                finishPreview(token);
                if(current(token)){playbackFailure="Voice unavailable";pause();message(Ui.s(R.string.ui_playback_failed_try_a_phone_voice_or));}
            });
        }
    };
    public void onDestroy(){
        destroyed=true;
        main.removeCallbacks(sleep);main.removeCallbacks(expire);
        loadCount++;
        update=null;
        if(making)cancelBackgroundJob();
        audiobook=null;
        if(jobLock!=null&&jobLock.isHeld())jobLock.release();
        pause();making=false;
        finishSession();
        if(soundscape!=null)soundscape.close();
        neural.close();
        unregisterReceiver(noisy);
        session.release();
        if(engine!=null)engine.shutdown();
        engine=null;
        worker.shutdown();
        super.onDestroy();
    }
}

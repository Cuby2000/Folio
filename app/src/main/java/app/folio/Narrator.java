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
    int pos,start,end,revision,loadCount;
    boolean playing,ready,loading;
    boolean autoPlay,phonePending,sessionStarted;
    final Runnable expire=()->{if(!playing)finishSession();};
    TextToSpeech engine;
    List<Voice> voices=new ArrayList<>();
    Voice voice;
    Neural neural;
    int speaker;
    Runnable previewFinished,voicesUpdated;
    String previewToken;
    boolean choosing,making,warned;
    volatile PhoneAudio capture;
    Recording archive;
    int[] order;
    String layout;
    File recordings(){return new File(getFilesDir(),"recordings");}
    String family(String book){return prefs.getString("family."+book,book);}
    String language(String book){return SAMPLE.equals(book)||Cast.EN.equals(book)?"en":Cast.ES.equals(book)?"es":prefs.getString("lang."+book,"");}
    String castLang(){String known=language(id);return prefs.getString("cast.lang."+id,known.startsWith("es")?"es":known.startsWith("en")?"en":Ui.preferred().getLanguage().equals("es")?"es":"en");}
    boolean castEnabled(){
        if(id==null||archive!=null)return false;
        String lang=language(id);
        boolean supported=Cast.demo(id)||lang.equals("en")||lang.startsWith("en-")||lang.equals("es")||lang.startsWith("es-");
        return prefs.getBoolean("cast.on."+id,false);
    }
    String castStatus="",playbackFailure="";
    static String voiceLanguage(int id){if(id<0)return "";Catalog p=Catalog.of(id);return p!=null?p.locale.getLanguage():id<100?"en":id==103?"ro":"es";}
    int defaultSpeaker(){return prefs.getInt("defaultNaturalVoice",Ui.preferredVoice());}
    int defaultForBook(String book){
        int preferred=defaultSpeaker();String lang=language(book);
        if(!lang.isEmpty()&&!lang.split("-")[0].equals(voiceLanguage(preferred))){int match=SetupRules.narrator(Locale.forLanguageTag(lang));if(match>=0)return match;}
        return preferred;
    }
    int castNarrator(){int chosen=prefs.getInt("defaultNaturalVoice",-1);return chosen>=0&&voiceLanguage(chosen).equals(castLang())?chosen:Cast.narrator(castLang());}
    void setDefaultSpeaker(int value){
        if(value<0)prefs.edit().remove("defaultNaturalVoice").apply();else prefs.edit().putInt("defaultNaturalVoice",value).apply();
        plannedLines=null;
        if(id!=null&&archive==null&&!prefs.getBoolean("manualSpeaker."+id,false)){
            pause();speaker=defaultForBook(id);saveSettings();if(speaker>=0&&VoicePacks.installed(getNoBackupFilesDir(),speaker))neural.warm(speaker);
        }
        refresh();
    }
    boolean castDownloading;
    private String plannedLang="";
    private List<String> plannedLines;
    private List<List<Cast.Part>> castParts;
    List<List<Cast.Part>> castPlan(){
        String lang=castLang();
        if(castParts==null||plannedLines!=lines||!lang.equals(plannedLang)){castParts=Cast.plan(lines,lang);int narrator=castNarrator();for(List<Cast.Part> sentence:castParts)for(int i=0;i<sentence.size();i++){Cast.Part p=sentence.get(i);if("Narrator".equals(p.character))sentence.set(i,new Cast.Part(p.text,p.character,narrator,p.pace,p.pitch));}plannedLang=lang;plannedLines=lines;}
        return castParts;
    }
    boolean castReady(){
        for(int voice:Cast.packs(castLang()))if(!Neural.assetsReady(this,voice))return false;
        return Neural.assetsReady(this,castNarrator());
    }
    void setCast(boolean enabled,String lang){
        if(id==null||archive!=null||making)return;
        pause();prefs.edit().putBoolean("cast.on."+id,enabled).putBoolean("castAsked."+id,true).putString("cast.lang."+id,lang).apply();plannedLines=null;
        refresh();
    }
    final LinkedHashMap<String,Integer> castJobs=new LinkedHashMap<>();
    long castQueuedAt;
    int castTicket;
    boolean castDestroyed;
    final Runnable castPoll=this::pollCast;
    void downloadCast(String lang){
        if(castDownloading)return;
        castJobs.clear();
        LinkedHashSet<Integer> ids=new LinkedHashSet<>();
        if(!"es".equals(lang))for(int v:Cast.packs("en"))ids.add(v);
        if(!"en".equals(lang))for(int v:Cast.packs("es"))ids.add(v);
        if(id!=null&&!"both".equals(lang)&&castLang().equals(lang))ids.add(castNarrator());
        for(int voice:ids)if(!Neural.assetsReady(this,voice))castJobs.put(DownloadWork.voiceKey(voice),voice);
        if(castJobs.isEmpty()){castStatus="";refresh();return;}
        castDownloading=true;castStatus="Queued in Downloads…";castQueuedAt=SystemClock.elapsedRealtime();castTicket++;
        for(int voice:castJobs.values())DownloadWork.voice(this,voice);
        refresh();main.removeCallbacks(castPoll);main.postDelayed(castPoll,700);
    }
    void pollCast(){
        if(!castDownloading||castDestroyed)return;
        final int ticket=castTicket;
        com.google.common.util.concurrent.ListenableFuture<List<androidx.work.WorkInfo>> future=
            androidx.work.WorkManager.getInstance(this).getWorkInfosByTag(DownloadWork.TAG);
        future.addListener(()->{
            if(castDestroyed||ticket!=castTicket||!castDownloading)return;
            int complete=0,active=0,failed=0,unknown=0;
            try{
                Map<String,androidx.work.WorkInfo> newest=new HashMap<>();
                for(androidx.work.WorkInfo w:future.get()){
                    String key=DownloadWork.label(w,DownloadWork.ITEM);if(!castJobs.containsKey(key))continue;
                    androidx.work.WorkInfo old=newest.get(key);
                    if(old==null||(!w.getState().isFinished()&&old.getState().isFinished())||
                        (w.getState().isFinished()==old.getState().isFinished()&&DownloadWork.submitted(w)>DownloadWork.submitted(old)))newest.put(key,w);
                }
                for(Map.Entry<String,Integer> item:castJobs.entrySet()){
                    if(Neural.assetsReady(this,item.getValue())){complete++;continue;}
                    androidx.work.WorkInfo w=newest.get(item.getKey());
                    if(w==null||DownloadWork.submitted(w)<System.currentTimeMillis()-(SystemClock.elapsedRealtime()-castQueuedAt)-1000&&w.getState().isFinished())unknown++;
                    else if(w.getState().isFinished())failed++;else active++;
                }
            }catch(Exception ignored){unknown=castJobs.size();}
            if(complete==castJobs.size()){
                castDownloading=false;castStatus="";refresh();message("Character voices ready. Tap Play.");return;
            }
            if(active==0&&SystemClock.elapsedRealtime()-castQueuedAt>6000&&(failed>0||unknown>0)){
                castDownloading=false;castStatus="";refresh();message("Voice download incomplete. Open Downloads to retry.");return;
            }
            castStatus="Character voices "+complete+"/"+castJobs.size()+" ready · see Downloads";refresh();main.postDelayed(castPoll,1000);
        },command->main.post(command));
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
        String name=castEnabled()?"Character cast v3 · "+castLang()+" · "+Neural.storageName(castNarrator()):speaker>=0?Neural.storageName(speaker):voice==null?"Phone":voice.getName();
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
        books=getSharedPreferences("books",0);
        neural=new Neural(this,main);
        speaker=defaultSpeaker();
        // Natural speech is initialized lazily on playback, not during service startup.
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
        Locale l=v.getLocale(), here=Ui.preferred();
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
                String text=SAMPLE.equals(source)?STORY:Cast.ES.equals(source)?Cast.ES_TEXT:Cast.EN.equals(source)?Cast.EN_TEXT:new File(getFilesDir(),source).isFile()?
                    Documents.read(openFileInput(source),Documents.MAX*4):"";
                List<String> all=Passages.split(text);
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
                    plannedLines=null;plannedLang="";castParts=null;
                    id=key;
                    archive=rec;order=saved;layout=signature;warned=false;
                    title=rec==null?books.getString(key,"The Lighthouse Keeper"):books.getString(source,rec.title)+" · "+Neural.displayRecordingName(rec.voice);
                    lines=parts;
                    pos=Math.max(0,Math.min(parts.size()-1,prefs.getInt(key,0)));
                    speed=prefs.getFloat("rate."+key,prefs.getFloat("speed",1f));
                    int previous=speaker;
                    int defaultVoice=defaultForBook(key);
                    boolean manual=prefs.getBoolean("manualSpeaker."+key,false);
                    speaker=manual?prefs.getInt("speaker."+key,defaultVoice):defaultVoice;
                    playbackFailure="";
                    if(rec!=null){speaker=-2;speed=rec.speed;}
                    if(speaker==-1 && ready)scanVoices();
                    // Opening a book must never depend on native model initialization.
                    if(speaker<0 && previous>=0)neural.close();
                    saveSettings();
                    checkpoint(prefs.getBoolean("done."+key,false));
                    metadata();
                    refresh();
                    if(autoPlay){autoPlay=false;boolean ask=!prefs.contains("cast.on."+key)&&!prefs.getBoolean("castAsked."+key,false)&&(Cast.demo(key)||prefs.getBoolean("dialogueFound."+key,false));if(!ask)play();}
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
    void play(){
        if(choosing||making||playing||loading||lines.isEmpty())return;
        playbackFailure="";neural.lastFailure="";
        if(castEnabled()&&!castReady()){downloadCast(castLang());return;}
        if(!castEnabled() && speaker==-1 && ready && !family(id).equals(id) && (voice==null || !voice.getLocale().getLanguage().equals(language(id)))){
            message(Ui.s(R.string.ui_select_a_phone_voice_in)+Ui.language(language(id))+Ui.s(R.string.ui_first));return;
        }
        if(!castEnabled() && speaker==-1 && !ready){
            phonePending=error==null;message(phonePending?Ui.s(R.string.ui_preparing_offline_voices):error);return;
        }
        if(!castEnabled() && speaker>=0 && !Neural.assetsReady(this,speaker)){DownloadWork.voice(this,speaker);message("Preparing your narrator. Check Downloads, then press Play.");return;}
        main.removeCallbacks(expire);
        try{
            startForegroundService(new Intent(this,Narrator.class).setAction("started"));
        }catch(IllegalStateException e){
            message(Ui.s(R.string.ui_open_folio_to_resume_playback));return;
        }
        playing=true;sessionStarted=true;
        session.setActive(true);
        state();
        startForeground(1,notification());
        if(audio.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){
            pause();message(Ui.s(R.string.ui_audio_is_currently_in_use));return;
        }
        prefs.edit().putBoolean("active",true).apply();
        checkpoint(false);
        speak();
    }
    public int onStartCommand(Intent i,int flags,int startId){
        if(i==null && !prefs.getBoolean("active",false)){stopSelf();return START_NOT_STICKY;}
        String action=i==null?"resume":i.getAction();
        if("stop".equals(action)){pause();finishSession();stopSelf();return START_NOT_STICKY;}
        if("pause".equals(action))pause();
        if("resume".equals(action) || "play".equals(action)){
            if(loading)autoPlay=true;else play();
        }
        if("previous".equals(action))seek(pos-1);
        if("next".equals(action))seek(pos+1);
        if(!sessionStarted && !autoPlay && !phonePending)stopSelf(startId);
        return playing||autoPlay?START_STICKY:START_NOT_STICKY;
    }
    public void onTaskRemoved(Intent root){
        if(playing)checkpoint(false);
        super.onTaskRemoved(root);
    }
    void finishSession(){
        main.removeCallbacks(expire);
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
        phonePending=autoPlay=false;
        if(!making)capture=null;
        revision++;
        start=end=0;
        if(playing){
            playing=false;
            prefs.edit().putBoolean("active",false).apply();
            neural.stop();
            if(engine!=null)engine.stop();
            if(lock.isHeld())lock.release();
            audio.abandonAudioFocusRequest(focus);
            state();
            checkpoint(false);
            stopForeground(STOP_FOREGROUND_DETACH);
            getSystemService(NotificationManager.class).notify(1,notification());
            main.postDelayed(expire,20*60*1000L);
        }
        refresh();
    }
    void seek(int index){
        if(lines.isEmpty()||loading||making)return;
        pos=Math.max(0,Math.min(index,lines.size()-1));
        start=end=0;
        checkpoint(false);
        if(playing)speak(); else refresh();
    }
    void speak(){
        lock.acquire(300000L);
        if(engine!=null)engine.setSpeechRate(speed);
        String token="read"+(++revision);
        Recording rec=archive==null?edition():archive;
        if(castEnabled()){
            List<List<Cast.Part>> plan=castPlan();
            neural.speakCast(rec,pos,plan.get(pos),pos+1<plan.size()?plan.get(pos+1):null,speed,
                this::refresh,()->listener.onDone(token),()->listener.onError(token),this::saveWarning);
        }else if(archive!=null || speaker>=0){

            neural.speak(rec,archive==null?pos:order[pos],archive!=null,lines.get(pos),
                archive==null && pos+1<lines.size()?lines.get(pos+1):null,speaker,speed,
                this::refresh,()->listener.onDone(token),()->listener.onError(token),this::saveWarning);
        }else{
            capture=new PhoneAudio(token,rec,pos);
            if(engine.speak(lines.get(pos),TextToSpeech.QUEUE_FLUSH,null,token)!=0)listener.onError(token);
        }
        refresh();
    }
    final UtteranceProgressListener listener=new UtteranceProgressListener(){
        boolean current(String token){return playing && ("read"+revision).equals(token);}
        public void onStart(String token){}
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
                if(current(token)){playbackFailure=neural.lastFailure.isEmpty()?"Check audio output or test the selected voice in Settings.":neural.lastFailure;pause();message("Playback failed: "+playbackFailure);}
            });
        }
    };
    public void onDestroy(){
        castDestroyed=true;castTicket++;main.removeCallbacks(castPoll);
        main.removeCallbacks(sleep);
        loadCount++;
        update=null;
        pause();
        finishSession();
        neural.close();
        unregisterReceiver(noisy);
        session.release();
        engine.shutdown();
        engine=null;
        worker.shutdown();
        super.onDestroy();
    }
}

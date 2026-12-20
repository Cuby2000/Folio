package app.folio;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.Build;
import androidx.work.*;
import java.io.*;
import java.util.*;
import java.util.zip.GZIPInputStream;
import java.util.concurrent.TimeUnit;

/** Persistent, deduplicated downloads owned by WorkManager, not a screen. */
public final class DownloadWork extends Worker {
    static final String TAG="folio.download", CHANNEL="folio_downloads", OPEN="app.folio.DOWNLOADS";
    static final String TITLE="title:", ITEM="item:", TIME="time:";
    public DownloadWork(Context c,WorkerParameters p){super(c,p);}
    static String voiceKey(int id){return "voice:"+VoicePacks.pack(id);}
    static String bookKey(BookSource b){return "book:"+b.id;}
    static void voice(Context c,int id){
        if(id<0||Neural.assetsReady(c,id))return;
        Ui.prefs().edit().remove("autoVoiceSkip."+voiceKey(id)).apply();
        enqueue(c,voiceKey(id),voiceTitle(id),new Data.Builder().putString("kind","voice").putInt("voice",id));
    }
    // Check actual files on every launch, not a flag set before the download finishes.
    static List<Integer> phoneVoices(Locale locale){return Arrays.asList(200,210);}
    static void defaultPackVoice(Context c,int id){
        if(id<0||Neural.assetsReady(c,id))return;
        enqueue(c,voiceKey(id),voiceTitle(id),new Data.Builder().putString("kind","voice").putInt("voice",id).putBoolean("defaultPack",true));
    }
    static void defaultPackDictionary(Context c,String code){
        if(DictionaryPack.installed(c,code))return;
        enqueue(c,"dictionary:"+code,"Dictionary · "+Languages.label(code),new Data.Builder().putString("kind","dictionary").putString("code",code).putBoolean("defaultPack",true));
    }
    static void defaultPackTranslation(Context c){
        enqueue(c,"language:en:es","English ↔ Spanish translator",new Data.Builder().putString("kind","language").putString("from","en").putString("to","es").putBoolean("defaultPack",true));
    }
    static String voiceTitle(int id){
        if(VoicePacks.pack(id)==0)return "English · Kokoro natural voices";
        if(VoicePacks.pack(id)==100)return "Spanish · Luna and Sol";
        return Neural.name(id);
    }
    static boolean autoVoices(){return Ui.prefs().getBoolean("autoPhoneVoices",true);}
    static boolean autoWifi(){return Ui.prefs().getBoolean("autoVoiceWifiOnly",false);}
    static void firstLanguage(Context context){firstLanguage(context,false);}
    static void firstLanguage(Context context,boolean useMobileNow){
        if(!autoVoices()&&!useMobileNow)return;
        Context c=context.getApplicationContext();Locale locale=Ui.phone();
        List<Integer> ids=phoneVoices(locale);if(ids.isEmpty())return;
        WorkManager manager=WorkManager.getInstance(c);
        com.google.common.util.concurrent.ListenableFuture<List<WorkInfo>> future=manager.getWorkInfosByTag(TAG);
        future.addListener(()->{
            if(!autoVoices()&&!useMobileNow)return;
            try{
                Map<String,WorkInfo> latest=new HashMap<>();
                for(WorkInfo w:future.get()){
                    String key=label(w,ITEM);WorkInfo old=latest.get(key);
                    if(old==null||(!w.getState().isFinished()&&old.getState().isFinished())||
                        (w.getState().isFinished()==old.getState().isFinished()&&submitted(w)>submitted(old)))latest.put(key,w);
                }
                if(!Ui.prefs().getBoolean("twoDefaultVoicesMigration",false)){
                    for(WorkInfo w:latest.values())if(w.getTags().contains("automaticVoice")&&!w.getState().isFinished()&&!label(w,ITEM).equals(voiceKey(200))&&!label(w,ITEM).equals(voiceKey(210)))manager.cancelWorkById(w.getId());
                    for(int id:ids)Ui.prefs().edit().remove("autoVoiceSkip."+voiceKey(id)).apply();
                    Ui.prefs().edit().putBoolean("twoDefaultVoicesMigration",true).apply();
                }
                for(int id:ids){
                    if(LanguagePack.removed(PremiumVoice.lang(id)))continue;
                    String key=voiceKey(id);
                    if(Neural.assetsReady(c,id))continue;
                    WorkInfo previous=latest.get(key);
                    if(previous!=null&&previous.getState()==WorkInfo.State.CANCELLED&&Ui.prefs().getBoolean("autoVoiceSkip."+key,false)){
                        Ui.prefs().edit().putBoolean("autoVoiceSkip."+key,true).apply();continue;
                    }
                    if(Ui.prefs().getBoolean("autoVoiceSkip."+key,false))continue;
                    Data.Builder request=new Data.Builder().putString("kind","voice").putInt("voice",id).putBoolean("automatic",true);
                    if(previous!=null&&!previous.getState().isFinished()){
                        // WorkManager constraints are immutable: replace only waiting Wi-Fi jobs,
                        // keeping the same pack key and resumable partial file. Never stop running work.
                        boolean waiting=previous.getState()==WorkInfo.State.ENQUEUED||previous.getState()==WorkInfo.State.BLOCKED;
                        boolean wifi=previous.getConstraints().getRequiredNetworkType()==NetworkType.UNMETERED;
                        boolean wasAutomatic=previous.getTags().contains("automaticVoice")||!Ui.prefs().getBoolean("wifiDownloads",false);
                        if(waiting&&wifi&&!autoWifi()&&(wasAutomatic||useMobileNow))
                            enqueue(c,key,voiceTitle(id),request,ExistingWorkPolicy.REPLACE);
                        continue;
                    }
                    if(autoVoices())enqueue(c,key,voiceTitle(id),request);
                }
            }catch(Exception e){android.util.Log.w("Folio","Could not schedule startup voices",e);}
        },command->new android.os.Handler(android.os.Looper.getMainLooper()).post(command));
    }
    static boolean wifiOnly(WorkInfo w){return w.getConstraints().getRequiredNetworkType()==NetworkType.UNMETERED;}
    static void mobileVoices(Context c){Ui.prefs().edit().putBoolean("autoVoiceWifiOnly",false).apply();firstLanguage(c,true);}
    static void allowMobileForQueued(Context context){
        Context c=context.getApplicationContext();WorkManager manager=WorkManager.getInstance(c);
        com.google.common.util.concurrent.ListenableFuture<List<WorkInfo>> pending=manager.getWorkInfosByTag(TAG);
        pending.addListener(()->{
            try{
                Set<String> seen=new HashSet<>();
                for(WorkInfo w:pending.get()){
                    if(w.getState()!=WorkInfo.State.ENQUEUED&&w.getState()!=WorkInfo.State.BLOCKED)continue;
                    if(!wifiOnly(w)||obsoleteVisual(w))continue;
                    String key=label(w,ITEM);
                    if(!seen.add(key))continue;
                    String raw=c.getSharedPreferences("download_specs",0).getString(key,null);if(raw==null)continue;
                    org.json.JSONObject spec=new org.json.JSONObject(raw);
                    Data.Builder data=new Data.Builder();
                    for(Iterator<String> it=spec.keys();it.hasNext();){
                        String k=it.next();Object v=spec.get(k);
                        if(v instanceof Boolean)data.putBoolean(k,(Boolean)v);
                        else if(v instanceof Integer)data.putInt(k,(Integer)v);
                        else if(v instanceof String)data.putString(k,(String)v);
                    }
                    data.putBoolean("mobileOverride",true);
                    enqueue(c,key,spec.optString("title",label(w,TITLE)),data,ExistingWorkPolicy.REPLACE);
                }
                Ui.notifyUser("Queued downloads can now use mobile data.");
            }catch(Exception e){Ui.notifyUser("Could not update queued downloads. Try again.");}
        },command->new android.os.Handler(android.os.Looper.getMainLooper()).post(command));
    }
    static void cancel(Context c,WorkInfo w){
        String key=label(w,ITEM);
        if(key.startsWith("voice:"))Ui.prefs().edit().putBoolean("autoVoiceSkip."+key,true).apply();
        WorkManager.getInstance(c).cancelWorkById(w.getId());
    }
    static String startupVoiceStatus(Context c){
        List<Integer> voices=phoneVoices(Ui.phone());
        if(voices.isEmpty())return "No natural voice pack available for the phone language";
        int ready=0;for(int id:voices)if(Neural.assetsReady(c,id))ready++;
        return ready==voices.size()?"English and Spanish narrators included":("Default narrators: "+ready+"/"+voices.size()+" ready"+(autoWifi()?" · Wi-Fi only":" · Wi-Fi or mobile data"));
    }
    static void book(Context c,BookSource b){
        enqueue(c,bookKey(b),b.title,new Data.Builder().putString("kind","book").putString("id",b.id)
            .putString("author",limit(b.author,1000)).putString("lang",limit(b.lang,80)).putString("cover",limit(b.cover,500)));
    }
    static void sound(Context c,SoundScenes.Track track){if(track==null||Soundscape.cached(c,track))return;enqueue(c,"sound:"+track.id,"Ambient sound · "+track.name,new Data.Builder().putString("kind","sound").putString("id",track.id));}
    static boolean obsoleteVisual(WorkInfo info){return label(info,ITEM).startsWith("visual:");}
    static void retireVisualDownloads(Context c){
        WorkManager manager=WorkManager.getInstance(c);
        android.content.SharedPreferences.Editor specs=c.getSharedPreferences("download_specs",0).edit();
        for(VisualAssets.Item item:VisualAssets.ITEMS){
            manager.cancelUniqueWork("visual:"+item.id);specs.remove("visual:"+item.id);
        }
        specs.apply();
    }
    static void visual(Context c,String id){/* Built into the APK; old calls must not enqueue network jobs. */}
    static void dictionary(Context c,String code){
        if(!DictionaryPack.available(code)||DictionaryPack.installed(c,code))return;
        enqueue(c,"dictionary:"+code,"Dictionary · "+Languages.label(code),new Data.Builder().putString("kind","dictionary").putString("code",code));
    }
    static void handwriting(Context c,String tag){
        if(tag==null||!tag.matches("[A-Za-z]{2,8}(-[A-Za-z0-9]{1,8})*"))return;
        enqueue(c,"handwriting:"+tag,Reader.tr("Handwriting: ","Escritura a mano: ","Scriere de mână: ","Écriture manuscrite : ")+Languages.label(tag),
            new Data.Builder().putString("kind","handwriting").putString("tag",tag));
    }
    static void language(Context c,String from,String to){
        if(from.equals(to))return;
        enqueue(c,"language:"+from+":"+to,Reader.tr("Translation languages: ","Idiomas de traducción: ","Limbi pentru traducere: ","Langues de traduction : ")+Ui.language(from)+" → "+Ui.language(to),
            new Data.Builder().putString("kind","language").putString("from",from).putString("to",to));
    }
    static String limit(String s,int max){return s==null?"":s.substring(0,Math.min(s.length(),max));}
    private static void enqueue(Context c,String key,String title,Data.Builder data){enqueue(c,key,title,data,ExistingWorkPolicy.KEEP);}
    private static void enqueue(Context c,String key,String title,Data.Builder data,ExistingWorkPolicy policy){
        title=limit(title,300);
        Data input=data.putString("title",title).build();
        android.content.SharedPreferences spec=c.getSharedPreferences("download_specs",0);
        spec.edit().putString(key,new org.json.JSONObject(input.getKeyValueMap()).toString()).commit();
        OneTimeWorkRequest.Builder builder=new OneTimeWorkRequest.Builder(DownloadWork.class)
            .setInputData(input).addTag(TAG).addTag(ITEM+key).addTag(TITLE+title).addTag(TIME+System.currentTimeMillis())
            .setConstraints(new Constraints.Builder().setRequiredNetworkType(key.equals("book:4507")||key.equals("book:1661")||key.equals("book:23")?NetworkType.NOT_REQUIRED:(!input.getBoolean("mobileOverride",false)&&(input.getBoolean("defaultPack",false)||(input.getBoolean("automatic",false)?autoWifi():Ui.prefs().getBoolean("wifiDownloads",false))))?NetworkType.UNMETERED:NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL,30,TimeUnit.SECONDS)
            .keepResultsForAtLeast(7,TimeUnit.DAYS);
        if(input.getBoolean("automatic",false))builder.addTag("automaticVoice");
        WorkManager.getInstance(c).enqueueUniqueWork(key,policy,builder.build());
    }
    static void retry(Context c,WorkInfo info){
        String key=label(info,ITEM);
        String raw=c.getSharedPreferences("download_specs",0).getString(key,null);
        if(raw==null)return;
        try{
            org.json.JSONObject spec=new org.json.JSONObject(raw);
            if("voice".equals(spec.optString("kind"))){voice(c,spec.optInt("voice",-1));return;}
            if("sound".equals(spec.optString("kind"))){sound(c,Soundscape.track(spec.getString("id")));return;}
            if("visual".equals(spec.optString("kind"))){visual(c,spec.getString("id"));return;}
            if("dictionary".equals(spec.optString("kind"))){dictionary(c,spec.getString("code"));return;}
            if("handwriting".equals(spec.optString("kind"))){handwriting(c,spec.getString("tag"));return;}
            if("language".equals(spec.optString("kind"))){language(c,spec.getString("from"),spec.getString("to"));return;}
            if("book".equals(spec.optString("kind")))book(c,new BookSource(spec.getString("id"),spec.getString("title"),spec.optString("author"),spec.optString("lang"),spec.optString("cover")));
        }catch(org.json.JSONException e){Ui.notifyUser("Could not restore download. Search for it again.");}
    }
    static long submitted(WorkInfo info){
        try{return Long.parseLong(label(info,TIME));}catch(NumberFormatException e){return 0;}
    }
    static String label(WorkInfo info,String prefix){
        for(String tag:info.getTags())if(tag.startsWith(prefix))return tag.substring(prefix.length());
        return "";
    }
    private int notificationId(){return 20000+(getId().hashCode()&0x3fffffff);}
    private Notification.Builder notification(String title,String text){
        Context c=getApplicationContext();
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL,"Folio downloads",NotificationManager.IMPORTANCE_LOW));
        Intent intent=new Intent(c,Reader.class).setAction(OPEN).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent open=PendingIntent.getActivity(c,0,intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(c,CHANNEL).setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title).setContentText(text).setContentIntent(open).setOnlyAlertOnce(true);
    }
    private ForegroundInfo foreground(String title,int p){
        Notification n=notification(title, p<0?"Downloading…":p+"% downloaded").setOngoing(true)
            .setProgress(100,Math.max(0,p),p<0)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel,"Cancel",WorkManager.getInstance(getApplicationContext()).createCancelPendingIntent(getId())).build();
        return Build.VERSION.SDK_INT>=29?new ForegroundInfo(notificationId(),n,ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC):new ForegroundInfo(notificationId(),n);
    }
    private int lastReported=-1;
    private void progress(String title,int p){
        if(isStopped()||Thread.currentThread().isInterrupted())throw new java.util.concurrent.CancellationException();
        if(p!=99&&lastReported>=0&&p-lastReported<5)return;
        if(p==lastReported)return;lastReported=p;
        try{
            setProgressAsync(new Data.Builder().putInt("percent",p).build()).get(10,TimeUnit.SECONDS);
            setForegroundAsync(foreground(title,p)).get(10,TimeUnit.SECONDS);
        }catch(InterruptedException e){Thread.currentThread().interrupt();throw new java.util.concurrent.CancellationException();}
        catch(Exception e){if(isStopped())throw new java.util.concurrent.CancellationException();}
    }
    @Override public Result doWork(){
        Context c=getApplicationContext();Data input=getInputData();String title=input.getString("title"),kind=input.getString("kind");
        if(title==null)return Result.failure();
        if("visual".equals(kind))return Result.success(new Data.Builder().putString("saved","visual").build());
        try{
            setForegroundAsync(foreground(title,-1)).get(20,TimeUnit.SECONDS);
            if(isStopped())return Result.retry();
            String result="";
            if("voice".equals(kind)){
                int id=input.getInt("voice",-1);
                if(id<0)return Result.failure();
                synchronized(VoicePacks.class){
                    if(isStopped())return Result.retry();
                    VoicePacks.download(c.getNoBackupFilesDir(),id,p->progress(title,p));
                    progress(title,99);Neural.prepareFiles(c,id);
                    if(isStopped())return Result.retry();
                }
                result="voice";
            }else if("sound".equals(kind)){
                SoundScenes.Track track=Soundscape.track(input.getString("id"));if(track==null)return Result.failure();Soundscape.download(c,track,this::isStopped);result="sound";
            }else if("visual".equals(kind)){
                VisualAssets.Item item=VisualAssets.get(input.getString("id"));if(item==null)return Result.failure();VisualAssets.download(c,item,this::isStopped);result="visual";
            }else if("dictionary".equals(kind)){
                String code=input.getString("code");if(!DictionaryPack.available(code))return Result.failure();
                synchronized(DictionaryPack.class){if(isStopped())return Result.retry();DictionaryPack.download(c,code,this::isStopped,p->progress(title,p));}result="dictionary";
            }else if("handwriting".equals(kind)){
                String tag=input.getString("tag");if(tag==null||!tag.matches("[A-Za-z]{2,8}(-[A-Za-z0-9]{1,8})*"))return Result.failure();
                com.google.android.gms.tasks.Tasks.await(com.google.mlkit.common.model.RemoteModelManager.getInstance().download(Handwriting.model(tag),new com.google.mlkit.common.model.DownloadConditions.Builder().build()),10,TimeUnit.MINUTES);
                result="handwriting";
            }else if("language".equals(kind)){
                String from=input.getString("from"),to=input.getString("to");
                if(from==null||to==null||from.equals(to))return Result.failure();
                com.google.mlkit.nl.translate.TranslatorOptions options=new com.google.mlkit.nl.translate.TranslatorOptions.Builder().setSourceLanguage(from).setTargetLanguage(to).build();
                try(com.google.mlkit.nl.translate.Translator translator=com.google.mlkit.nl.translate.Translation.getClient(options)){
                    com.google.android.gms.tasks.Tasks.await(translator.downloadModelIfNeeded(new com.google.mlkit.common.model.DownloadConditions.Builder().build()),10,TimeUnit.MINUTES);
                }
                result="language";
            }else if("book".equals(kind)){
                String id=input.getString("id");
                if(id==null)return Result.failure();
                BookSource b=new BookSource(id,title,input.getString("author"),input.getString("lang"),input.getString("cover"));
                android.content.SharedPreferences prefs=Ui.prefs();
                String saved=prefs.getString("catalog."+id,null);
                if(saved!=null&&c.getSharedPreferences("books",0).contains(saved)&&new File(c.getFilesDir(),saved).isFile())result=saved;
                else{
                    if(id.startsWith("arxiv:")){result=ArxivCatalog.save(c,b);}
                    else if(id.startsWith("ug:")||id.startsWith("oa:")||id.startsWith("doab:")||id.startsWith("ti:")||id.startsWith("elg:")||id.startsWith("mb:")||id.startsWith("wl:")){result=OpenBookCatalog.save(c,b); }
                    else{
                    String text=b.included()?b.body(Documents.read(new GZIPInputStream(c.getAssets().open("books/"+id+".pack")),2000000)):
                        id.startsWith("ia:")?ExtraCatalog.archiveText(b):id.startsWith("pmc:")?ResearchSource.text(b):id.startsWith("se:")?StandardCatalog.text(b,c.getCacheDir()):b.wiki()?b.wikiText(c.getCacheDir()):b.gutenberg();
                    if(isStopped()||Thread.currentThread().isInterrupted())return Result.retry();
                    if(c.getFilesDir().getUsableSpace()<text.length()*4L+1000000L)throw new IOException("Not enough free storage");
                    result=Documents.save(c,title,text);
                    }
                    prefs.edit().putLong("acquired."+id,System.currentTimeMillis()).putString("catalog."+id,result)
                        .putString("lang."+result,b.lang.split(",")[0]).putString("cover."+result,b.coverUrl()).commit();
                }
            }else return Result.failure();
            if(isStopped())return Result.retry();
            complete(title,"Download complete");
            return Result.success(new Data.Builder().putString("saved",result).build());
        }catch(Exception e){
            if(isStopped()||e instanceof InterruptedException||e instanceof java.util.concurrent.CancellationException)return Result.retry();
            String reason=e.getMessage()==null?"Check your connection and storage":limit(e.getMessage(),200);
            if(getRunAttemptCount()<2&&(e instanceof IOException||e instanceof java.util.concurrent.ExecutionException||e instanceof java.util.concurrent.TimeoutException))return Result.retry();
            complete(title,"Download failed — open Folio to retry");
            return Result.failure(new Data.Builder().putString("error",reason).build());
        }
    }
    private void complete(String title,String text){
        try{getApplicationContext().getSystemService(NotificationManager.class).notify(notificationId()^0x40000000,
            notification(title,text).setSmallIcon(android.R.drawable.stat_sys_download_done).setAutoCancel(true).build());}
        catch(SecurityException ignored){}
    }
}

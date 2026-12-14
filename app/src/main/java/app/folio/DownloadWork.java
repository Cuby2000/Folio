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
        if(id<0||VoicePacks.installed(c.getNoBackupFilesDir(),id))return;
        enqueue(c,voiceKey(id),Neural.name(id),new Data.Builder().putString("kind","voice").putInt("voice",id));
    }
    // Automatic setup uses the phone language, never the UI override. Download each model once.
    static void firstLanguage(Context c){
        String lang=Ui.phone().getLanguage();
        if(Ui.prefs().getBoolean("initialVoicePacks.v1."+lang,false))return;
        LinkedHashSet<Integer> ids=new LinkedHashSet<>();
        if("en".equals(lang))ids.add(3);
        if("es".equals(lang)){ids.add(100);ids.add(102);ids.add(52000);ids.add(53000);}
        if("ro".equals(lang))ids.add(103);
        int preferred=SetupRules.narrator(Ui.phone());if(preferred>=0)ids.add(preferred);
        for(Catalog pack:Catalog.packs.values())if(pack.locale.getLanguage().equals(lang))ids.add(pack.base);
        HashSet<Integer> queued=new HashSet<>();
        for(int id:ids)if(queued.add(VoicePacks.pack(id))&&!VoicePacks.installed(c.getNoBackupFilesDir(),id))
            enqueue(c,voiceKey(id),Neural.name(id),new Data.Builder().putString("kind","voice").putInt("voice",id).putBoolean("automatic",true));
        Ui.prefs().edit().putBoolean("initialVoicePacks.v1."+lang,true).apply();
    }
    static void book(Context c,BookSource b){
        enqueue(c,bookKey(b),b.title,new Data.Builder().putString("kind","book").putString("id",b.id)
            .putString("author",limit(b.author,1000)).putString("lang",limit(b.lang,80)).putString("cover",limit(b.cover,500)));
    }
    static void visual(Context c,String id){VisualAssets.Item item=VisualAssets.get(id);if(item==null||VisualAssets.installed(c,item))return;enqueue(c,"visual:"+id,item.name,new Data.Builder().putString("kind","visual").putString("id",id));}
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
    private static void enqueue(Context c,String key,String title,Data.Builder data){
        title=limit(title,300);
        Data input=data.putString("title",title).build();
        android.content.SharedPreferences spec=c.getSharedPreferences("download_specs",0);
        spec.edit().putString(key,new org.json.JSONObject(input.getKeyValueMap()).toString()).commit();
        OneTimeWorkRequest work=new OneTimeWorkRequest.Builder(DownloadWork.class)
            .setInputData(input).addTag(TAG).addTag(ITEM+key).addTag(TITLE+title).addTag(TIME+System.currentTimeMillis())
            .setConstraints(new Constraints.Builder().setRequiredNetworkType(key.equals("book:4507")||key.equals("book:1661")||key.equals("book:23")?NetworkType.NOT_REQUIRED:(input.getBoolean("automatic",false)||Ui.prefs().getBoolean("wifiDownloads",false))?NetworkType.UNMETERED:NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL,30,TimeUnit.SECONDS)
            .keepResultsForAtLeast(7,TimeUnit.DAYS).build();
        WorkManager.getInstance(c).enqueueUniqueWork(key,ExistingWorkPolicy.KEEP,work);
    }
    static void retry(Context c,WorkInfo info){
        String key=label(info,ITEM);
        String raw=c.getSharedPreferences("download_specs",0).getString(key,null);
        if(raw==null)return;
        try{
            org.json.JSONObject spec=new org.json.JSONObject(raw);
            if("voice".equals(spec.optString("kind"))){voice(c,spec.optInt("voice",-1));return;}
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
        try{
            setForegroundAsync(foreground(title,-1)).get(20,TimeUnit.SECONDS);
            if(isStopped())return Result.retry();
            String result="";
            if("voice".equals(kind)){
                int id=input.getInt("voice",-1);
                if(id<0)return Result.failure();
                VoicePacks.download(c.getNoBackupFilesDir(),id,p->progress(title,p));
                result="voice";
            }else if("visual".equals(kind)){
                VisualAssets.Item item=VisualAssets.get(input.getString("id"));if(item==null)return Result.failure();VisualAssets.download(c,item,this::isStopped);result="visual";
            }else if("dictionary".equals(kind)){
                String code=input.getString("code");if(!DictionaryPack.available(code))return Result.failure();
                DictionaryPack.download(c,code,this::isStopped,p->progress(title,p));result="dictionary";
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
                    else if(id.startsWith("ug:")||id.startsWith("oa:")||id.startsWith("doab:")||id.startsWith("ti:")||id.startsWith("elg:")){result=OpenBookCatalog.save(c,b); }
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

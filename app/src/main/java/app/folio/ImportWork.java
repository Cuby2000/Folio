package app.folio;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.database.Cursor;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import androidx.annotation.NonNull;
import androidx.work.*;
import java.io.File;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.TimeUnit;

/** A selected document survives the reader activity and process being destroyed. */
public final class ImportWork extends Worker {
    private static final String CHANNEL="folio_imports";
    static final String OPEN="app.folio.OPEN_IMPORT";
    private long lastUpdate;
    public ImportWork(@NonNull Context c,@NonNull WorkerParameters p){super(c,p);}

    static Operation enqueue(Context c,Uri uri,String session){
        return enqueue(c,uri,false,session);
    }
    static Operation enqueue(Context c,Uri uri,boolean deduplicate,String session){
        return enqueue(c,uri,deduplicate,null,false,session);
    }
    static Operation enqueueFile(Context c,Uri uri,String key,String session){return enqueue(c,uri,true,key,false,session);}
    static Operation enqueueTree(Context c,Uri uri,String session){return enqueue(c,uri,false,null,true,session);}
    private static Operation enqueue(Context c,Uri uri,boolean deduplicate,String key,boolean tree,String session){
        Data data=new Data.Builder().putString("uri",uri.toString()).putBoolean("deduplicate",deduplicate).putString("key",key).putBoolean("tree",tree).putString("session",session).build();
        OneTimeWorkRequest.Builder builder=new OneTimeWorkRequest.Builder(ImportWork.class).setInputData(data).addTag("folio-import");
        if(session!=null)builder.addTag(session);
        if(tree)builder.addTag("folio-import-folder");
        OneTimeWorkRequest request=builder.build();
        return WorkManager.getInstance(c).enqueueUniqueWork("folio-file-imports",ExistingWorkPolicy.APPEND_OR_REPLACE,request);
    }
    private void scanTree(Uri tree) throws Exception {
        Context c=getApplicationContext();
        ArrayDeque<String> pending=new ArrayDeque<>();Set<String> visited=new HashSet<>();
        pending.add(DocumentsContract.getTreeDocumentId(tree));int queued=0;
        while(!pending.isEmpty()){
            if(isStopped()||Thread.currentThread().isInterrupted())throw new CancellationException();
            String parent=pending.remove();if(!visited.add(parent))continue;
            Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,parent);
            try(Cursor cursor=c.getContentResolver().query(children,new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_MIME_TYPE},null,null,null)){
                if(cursor==null)throw new IllegalStateException("Could not read selected folder");
                while(cursor.moveToNext()){
                    if(isStopped()||Thread.currentThread().isInterrupted())throw new CancellationException();
                    String id=cursor.getString(0),name=cursor.getString(1);
                    if(id==null||name==null||name.startsWith("."))continue;
                    if(DocumentsContract.Document.MIME_TYPE_DIR.equals(cursor.getString(2)))pending.add(id);
                    else if(SetupRules.supported(name)){
                        enqueue(c,DocumentsContract.buildDocumentUriUsingTree(tree,id),true,null,false,getInputData().getString("session")).getResult().get(30,TimeUnit.SECONDS);queued++;
                        update("Finding books",0,"Queued "+queued+" files",0,0);
                    }
                }
            }
        }
        finished("Folder scanned",queued+" books queued for import.");
    }
    private static String importKey(Context c,Uri uri){
        long size=-1;
        try(Cursor cursor=c.getContentResolver().query(uri,new String[]{OpenableColumns.SIZE},null,null,null)){
            if(cursor!=null&&cursor.moveToFirst()&&!cursor.isNull(0))size=cursor.getLong(0);
        }catch(RuntimeException ignored){}
        String path=DocumentsContract.isDocumentUri(c,uri)?uri.getAuthority()+"/"+DocumentsContract.getDocumentId(uri):uri.toString();
        return path+"#"+size;
    }
    private int notificationId(){return 30000+(getId().hashCode()&0x1fffffff);}
    private Notification.Builder notification(String title,String detail){
        Context c=getApplicationContext();
        c.getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(CHANNEL,"Book imports",NotificationManager.IMPORTANCE_LOW));
        Intent intent=new Intent(c,Reader.class).setAction(OPEN).putExtra("session",getInputData().getString("session")).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent open=PendingIntent.getActivity(c,notificationId(),intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(c,CHANNEL).setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title).setContentText(detail).setStyle(new Notification.BigTextStyle().bigText(detail))
            .setContentIntent(open).setOnlyAlertOnce(true);
    }
    private ForegroundInfo foreground(String name,String detail,long done,long total){
        int percent=total>0?(int)Math.max(0,Math.min(100,100.0*done/total)):0;
        Notification n=notification(name,detail).setOngoing(true).setProgress(100,percent,total<=0).build();
        return Build.VERSION.SDK_INT>=29?new ForegroundInfo(notificationId(),n,ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC):new ForegroundInfo(notificationId(),n);
    }
    private void update(String name,int stage,String detail,long done,long total){
        if(isStopped()||Thread.currentThread().isInterrupted())throw new CancellationException();
        long now=SystemClock.elapsedRealtime();
        if(now-lastUpdate<1000)return;
        lastUpdate=now;
        String displayName=name==null?"Document":name.substring(0,Math.min(300,name.length()));
        String displayDetail=detail==null?"Working…":detail.substring(0,Math.min(500,detail.length()));
        setProgressAsync(new Data.Builder().putString("name",displayName).putInt("stage",stage).putString("detail",displayDetail).putLong("done",done).putLong("total",total).build());
        try{getApplicationContext().getSystemService(NotificationManager.class).notify(notificationId(),foreground(name,detail,done,total).getNotification());}
        catch(SecurityException ignored){}
    }
    private void finished(String title,String detail){
        try{getApplicationContext().getSystemService(NotificationManager.class).notify(notificationId()^0x40000000,
            notification(title,detail).setAutoCancel(true).build());}catch(SecurityException ignored){}
    }
    @NonNull @Override public Result doWork(){
        Context c=getApplicationContext();String source=getInputData().getString("uri");
        if(source==null){finished("Book import failed","No document was selected.");return Result.success(new Data.Builder().putString("error","No document was selected.").build());}
        String id=getId().toString();
        File dir=new File(new File(c.getFilesDir(),"import-jobs"),id);
        try{
            setForegroundAsync(foreground("Importing book","Preparing document…",0,0)).get(20,TimeUnit.SECONDS);
            if(getInputData().getBoolean("tree",false)){
                scanTree(Uri.parse(source));return Result.success();
            }
            if(c.getSharedPreferences("import-jobs",0).getBoolean(id,false)){
                ImportCheckpoint.remove(dir);return Result.success(new Data.Builder().putString("book",id).build());
            }
            Uri uri=Uri.parse(source);
            String key=getInputData().getString("key");
            if(key==null&&getInputData().getBoolean("deduplicate",false))key=importKey(c,uri);
            if(key!=null){
                String old=c.getSharedPreferences("imports",0).getString(key,null);
                if(old!=null&&c.getSharedPreferences("books",0).contains(old)&&new File(c.getFilesDir(),old).isFile()){
                    ImportCheckpoint.remove(dir);finished("Already imported","This book is already in your library.");return Result.success(new Data.Builder().putString("book",old).putBoolean("duplicate",true).build());
                }
            }
            Documents.load(c,uri,this::update,dir,id);
            if(key!=null&&!c.getSharedPreferences("imports",0).edit().putString(key,id).commit())throw new java.io.IOException("Could not record completed import");
            if(!c.getSharedPreferences("import-jobs",0).edit().putBoolean(id,true).commit())throw new java.io.IOException("Could not finish import");
            ImportCheckpoint.remove(dir);
            finished("Book imported","Your book is ready in your library.");
            return Result.success(new Data.Builder().putString("book",id).build());
        }catch(Exception | StackOverflowError | OutOfMemoryError error){
            if(isStopped()||Thread.currentThread().isInterrupted()||error instanceof CancellationException)return Result.retry();
            ImportCheckpoint.remove(dir);
            String detail=Documents.describe(error);
            android.util.Log.w("FolioImport","Background import failed",error);
            finished("Book import failed",detail);
            // A failed file must not cancel the other imports queued behind it.
            return Result.success(new Data.Builder().putString("error",detail).build());
        }
    }
}

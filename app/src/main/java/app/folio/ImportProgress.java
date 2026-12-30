package app.folio;

import android.content.Intent;
import android.os.Build;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Observer;
import androidx.work.WorkInfo;
import androidx.work.WorkManager;
import java.util.*;

/** Displays persistent WorkManager jobs without owning or cancelling them. */
final class ImportProgress {
    static final String PREFIX="folio-import-session-", KEY="import.progress.session";
    final Reader r;
    LiveData<List<WorkInfo>> source;
    Observer<List<WorkInfo>> observer;
    List<WorkInfo> latest=Collections.emptyList();
    final Set<UUID> legacyIds=new HashSet<>();
    ImportScreen screen;
    String session;
    boolean batch,hidden,legacy;
    int expected;
    ImportProgress(Reader r){this.r=r;}

    String begin(boolean batch,int expected){
        String id=PREFIX+UUID.randomUUID();
        r.getPreferences(0).edit().putString(KEY,id).putBoolean(id+".batch",batch).putInt(id+".expected",expected).apply();
        watch(id,batch,false);
        show();
        if(Build.VERSION.SDK_INT>=33&&r.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED
            &&!r.getPreferences(0).getBoolean("askedImportNotifications",false)){
            r.getPreferences(0).edit().putBoolean("askedImportNotifications",true).apply();
            r.requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},74);
        }
        return id;
    }
    void queued(androidx.work.Operation operation){
        String submitted=session;
        operation.getResult().addListener(()->{
            try{operation.getResult().get();}
            catch(Exception e){
                if(!submitted.equals(session)||r.isDestroyed())return;
                expected=Math.max(0,expected-1);
                r.getPreferences(0).edit().putInt(session+".expected",expected).apply();
                Ui.notifyUser("A document could not be queued. Please select it again.");
                if(expected==0){if(screen!=null){screen.dismiss();screen=null;}r.getPreferences(0).edit().remove(KEY).remove(session+".batch").remove(session+".expected").apply();closeObserver();refreshHome();}
                else render();
            }
        },r::runOnUiThread);
    }
    void restore(){
        String id=r.getPreferences(0).getString(KEY,null);
        if(id!=null)watch(id,r.getPreferences(0).getBoolean(id+".batch",false),false);
        else watch("folio-import",true,true);
    }
    void open(Intent intent){
        String id=intent.getStringExtra("session");
        if(id!=null&&id.startsWith(PREFIX)){
            r.getPreferences(0).edit().putString(KEY,id).apply();
            if(!id.equals(session))watch(id,r.getPreferences(0).getBoolean(id+".batch",false),false);
        }
        hidden=false;render();
    }
    private void watch(String id,boolean batch,boolean legacy){
        closeObserver();
        if(screen!=null){screen.dismiss();screen=null;}
        this.session=id;this.batch=batch;this.legacy=legacy;hidden=false;legacyIds.clear();latest=Collections.emptyList();
        expected=legacy?0:r.getPreferences(0).getInt(id+".expected",1);
        source=WorkManager.getInstance(r).getWorkInfosByTagLiveData(id);
        observer=jobs->{latest=jobs==null?Collections.emptyList():jobs;render();};
        source.observeForever(observer);
        refreshHome();
    }
    private void show(){
        if(hidden||r.isFinishing()||r.isDestroyed()||screen!=null&&screen.isShowing())return;
        screen=new ImportScreen(r,batch,null,()->{
            hidden=true;
            if(screen!=null){screen.dismiss();screen=null;}
            else if(r.importProgress!=null){r.importProgress.dismiss();r.importProgress=null;}
        });
        screen.show();
        screen.update("Preparing document…",0,"Waiting for import to start…",0,0);
    }
    void render(){
        if(r.isFinishing()||r.isDestroyed())return;
        List<WorkInfo> jobs=new ArrayList<>();
        for(WorkInfo job:latest){
            if(legacy){
                boolean newer=false;for(String tag:job.getTags())if(tag.startsWith(PREFIX)){newer=true;break;}
                if(newer)continue;
                if(!job.getState().isFinished())legacyIds.add(job.getId());
                if(!legacyIds.contains(job.getId()))continue;
            }
            jobs.add(job);
        }
        refreshHome();
        if(jobs.isEmpty())return;
        if(!legacy&&jobs.size()<expected){show();return;}
        WorkInfo current=null;int done=0,total=0,errors=0;String error=null,book=null;
        for(WorkInfo job:jobs){
            boolean folder=job.getTags().contains("folio-import-folder");
            if(!folder){total++;if(job.getState().isFinished())done++;}
            if(!job.getState().isFinished()&&(current==null||job.getState()==WorkInfo.State.RUNNING))current=job;
            String problem=job.getOutputData().getString("error");
            if(problem!=null||job.getState()==WorkInfo.State.FAILED||job.getState()==WorkInfo.State.CANCELLED){errors++;if(error==null)error=problem==null?"The import did not finish.":problem;}
            String imported=job.getOutputData().getString("book");if(imported!=null)book=imported;
        }
        if(current!=null){
            show();if(screen==null||!screen.isShowing())return;
            androidx.work.Data data=current.getProgress();
            String name=data.getString("name"),detail=data.getString("detail");
            screen.update(name==null?"Preparing document…":name,data.getInt("stage",0),detail==null?"Waiting for import to start…":detail,data.getLong("done",0),data.getLong("total",0));
            if(batch&&total>0)screen.batchCount(done,total);
            screen.notificationStatus();return;
        }
        if(hidden||!r.importForeground())return;
        boolean visible=screen!=null&&screen.isShowing();
        if(!legacy)r.getPreferences(0).edit().remove(KEY).remove(session+".batch").remove(session+".expected").apply();
        closeObserver();
        latest=Collections.emptyList();
        refreshHome();
        final String imported=book;
        if(errors==0&&!batch&&imported!=null&&visible&&r.n!=null&&!r.n.loading&&!r.n.making){
            screen.update(r.n.books.getString(imported,"Imported book"),3,"Finding chapters and opening book…",0,0);
            r.importProgress=screen;r.busy=true;r.openReader();r.n.open(imported);r.importingBookId=imported;
            if(!r.n.loading)r.finishSingleImport();
            screen=null;return;
        }
        if(screen!=null){screen.dismiss();screen=null;}
        String message=errors>0?(batch?errors+" import(s) could not finish.\n\n":"")+error:
            batch?done+" book(s) processed. Your imported books are in the library.":"Your book is ready in your library.";
        FolioSheet.Builder result=new FolioSheet.Builder(r).setTitle(errors>0?"Import could not finish":"Import complete").setMessage(message);
        if(imported!=null&&errors==0&&!batch)result.setPositiveButton("Open book",(d,i)->r.openImportedBook(imported));
        result.setNegativeButton(Ui.s(R.string.ui_done),null).show();
    }
    void resume(){hidden=false;render();if(screen!=null)screen.notificationStatus();}
    void reopen(){hidden=false;show();render();}
    boolean available(){return source!=null&&(!legacy||!legacyIds.isEmpty());}
    private void refreshHome(){if(r.home!=null)r.home.refreshImport();}
    void notificationChanged(){if(screen!=null)screen.notificationStatus();}
    private void closeObserver(){if(source!=null&&observer!=null)source.removeObserver(observer);source=null;observer=null;}
    void close(){closeObserver();if(screen!=null)screen.dismiss();screen=null;}
}

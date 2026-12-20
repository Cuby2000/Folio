package app.folio;

import android.content.Context;
import androidx.work.*;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.common.model.RemoteModelManager;
import com.google.mlkit.nl.translate.TranslateRemoteModel;
import java.io.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Remove only downloaded language resources, leaving shared and immutable APK assets intact. */
final class PackRemoval {
    static volatile boolean inProgress;
    static void confirm(Reader r,String code,Runnable refresh){
        if(inProgress||r.n==null||r.n.making||r.n.choosing||r.n.loading){Ui.notifyUser("Finish the active task before removing a language pack.");return;}
        new FolioSheet.Builder(r).setTitle("Remove "+LanguagePack.nativeName(code)+" pack?")
            .setMessage("Removes downloaded language-specific voice files, the offline dictionary and the downloaded translation model. Shared and built-in voice files remain. Translations with other languages may need their models downloaded again. Your books, saved audio and notes are kept.")
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Remove",(d,i)->remove(r,code,refresh)).show();
    }
    private static void remove(Reader r,String code,Runnable refresh){
        if(inProgress||r.n==null||r.n.making||r.n.choosing||r.n.loading)return;
        inProgress=true;
        r.n.pause();
        java.util.concurrent.Future<?> released=r.n.neural.releaseForRemoval();
        Context c=r.getApplicationContext();
        Ui.prefs().edit().putBoolean("pack.removed."+code,true).apply();
        WorkManager wm=WorkManager.getInstance(c);
        r.n.worker.execute(()->{
            boolean ok=true;
            try{
                released.get(60,TimeUnit.SECONDS);
                Set<String> keys=new HashSet<>();
                for(int id:LanguagePack.models(code))if(!LanguagePack.shared(id,code)&&!PremiumVoice.is(id)&&id!=230)keys.add(DownloadWork.voiceKey(id));
                keys.add("dictionary:"+code);
                for(WorkInfo w:wm.getWorkInfosByTag(DownloadWork.TAG).get(30,TimeUnit.SECONDS)){
                    String key=DownloadWork.label(w,DownloadWork.ITEM);
                    if(key.startsWith("language:")){
                        String[] pair=key.split(":");
                        if(pair.length==3&&(code.equals(pair[1])||code.equals(pair[2])))keys.add(key);
                    }
                }
                for(String key:keys)wm.cancelUniqueWork(key).getResult().get(30,TimeUnit.SECONDS);
                synchronized(VoicePacks.class){
                    for(int id:LanguagePack.models(code)){
                        if(LanguagePack.shared(id,code)||PremiumVoice.is(id)||id==230)continue;
                        File f=VoicePacks.file(c.getNoBackupFilesDir(),id);
                        if(f.exists()&&!f.delete())ok=false;
                        if(id<100){File unpacked=new File(c.getNoBackupFilesDir(),"kokoro-v1-en8/model.int8.onnx");if(unpacked.exists()&&!unpacked.delete())ok=false;}
                    }
                }
                synchronized(DictionaryPack.class){File f=DictionaryPack.file(c,code);if(f.exists()&&!f.delete())ok=false;}
                if(LanguagePack.translation(code)&&!"en".equals(code)){
                    TranslateRemoteModel model=new TranslateRemoteModel.Builder(code).build();
                    RemoteModelManager manager=RemoteModelManager.getInstance();
                    if(Tasks.await(manager.isModelDownloaded(model),30,TimeUnit.SECONDS))
                        Tasks.await(manager.deleteDownloadedModel(model),30,TimeUnit.SECONDS);
                }
            }catch(Exception e){ok=false;android.util.Log.w("Folio","Language pack removal incomplete",e);}
            inProgress=false;
            boolean done=ok;
            r.runOnUiThread(()->{if(!r.isDestroyed()){Ui.notifyUser(done?"Downloaded language resources removed. Shared voices remain.":"Some resources could not be removed. Please retry.");refresh.run();}});
        });
    }
}

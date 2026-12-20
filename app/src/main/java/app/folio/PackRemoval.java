package app.folio;

import android.content.Context;
import androidx.work.*;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.common.model.RemoteModelManager;
import com.google.mlkit.nl.translate.TranslateRemoteModel;
import java.io.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Delete only unshared downloaded speech resources, dictionary copies and translation models. */
final class PackRemoval {
    static void confirm(Reader r,String code,Runnable refresh){
        if(r.n==null||r.n.making||r.n.choosing||r.n.loading||r.n.rendering()||r.n.castDownloading){Ui.notifyUser("Finish the active task before removing a language pack.");return;}
        new FolioSheet.Builder(r).setTitle("Remove "+LanguagePack.nativeName(code)+" resources?")
            .setMessage("Removes downloaded, language-specific voice models, the extracted offline dictionary and the translation model. Shared models and the original files in the APK remain. Your books, translations, recordings and notes are kept. Cancel active resource downloads first.")
            .setNegativeButton("Cancel",null).setPositiveButton("Remove",(d,i)->remove(r,code,refresh)).show();
    }
    private static void remove(Reader r,String code,Runnable refresh){
        Narrator n=r.n;if(n==null||n.making||n.choosing||n.loading||n.rendering()||n.castDownloading)return;
        n.pause();n.making=true;Context c=n.getApplicationContext();
        ArrayList<Integer> voices=new ArrayList<>();
        for(int id:LanguagePack.models(code))if(!LanguagePack.shared(id,code)&&!PremiumVoice.is(id)&&id!=230&&VoiceStorage.hasCopy(c,id))voices.add(id);
        n.worker.execute(()->{
            String error=null;
            try{
                Set<String> keys=new HashSet<>();for(int id:voices)keys.add(DownloadWork.voiceKey(id));keys.add("dictionary:"+code);
                for(WorkInfo w:WorkManager.getInstance(c).getWorkInfosByTag(DownloadWork.TAG).get(30,TimeUnit.SECONDS)){
                    if(w.getState().isFinished())continue;
                    String key=DownloadWork.label(w,DownloadWork.ITEM);
                    String[] pair=key.split(":");
                    if(keys.contains(key)||pair.length==3&&"language".equals(pair[0])&&(code.equals(pair[1])||code.equals(pair[2])))throw new IOException("Cancel active downloads for this language first.");
                }
            }catch(Exception e){error=e.getMessage();}
            final String problem=error;
            n.main.post(()->{
                if(problem!=null){finish(n,r,refresh,problem);return;}
                removeVoice(n,r,code,voices,0,refresh);
            });
        });
    }
    private static void removeVoice(Narrator n,Reader r,String code,List<Integer> voices,int index,Runnable refresh){
        if(index<voices.size()){
            int id=voices.get(index);
            Ui.prefs().edit().putBoolean("autoVoiceSkip."+DownloadWork.voiceKey(id),true).apply();
            n.neural.removeVoice(id,error->{if(error!=null)finish(n,r,refresh,error);else removeVoice(n,r,code,voices,index+1,refresh);});
            return;
        }
        Context c=n.getApplicationContext();
        n.worker.execute(()->{
            String error=null;
            try{
                synchronized(DictionaryPack.class){
                    File f=DictionaryPack.file(c,code);
                    if(f.exists()&&!f.delete())throw new IOException("Could not remove dictionary");
                }
                if(LanguagePack.translation(code)&&!"en".equals(code)){
                    TranslateRemoteModel model=new TranslateRemoteModel.Builder(code).build();
                    RemoteModelManager manager=RemoteModelManager.getInstance();
                    if(Tasks.await(manager.isModelDownloaded(model),30,TimeUnit.SECONDS))Tasks.await(manager.deleteDownloadedModel(model),30,TimeUnit.SECONDS);
                }
            }catch(Exception e){error=e.getMessage();}
            String result=error;n.main.post(()->finish(n,r,refresh,result));
        });
    }
    private static void finish(Narrator n,Reader r,Runnable refresh,String error){
        n.making=false;n.refresh();
        Ui.notifyUser(error==null?"Downloaded resources removed. Shared and included models remain; books and saved audio were kept.":"Some resources could not be removed: "+error);
        if(!r.isDestroyed())refresh.run();
    }
}

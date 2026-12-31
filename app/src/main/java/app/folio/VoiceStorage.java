package app.folio;
import java.io.*;
import android.content.Context;
import androidx.work.*;
import java.util.concurrent.TimeUnit;

/** Removes local model files, never generated recordings or APK assets. */
final class VoiceStorage {
    static final String NAME="Ultra Natural Voices";
    static String display(String value){return value==null?"":value.replaceAll(" · headings audio-[0-9a-f-]{36}","").replaceAll("Qwen [A-Z]{2} v1",NAME).replace("Qwen3-TTS",NAME).replace("Qwen",NAME);}
    static File[] paths(Context c,int id){
        File root=c.getNoBackupFilesDir();
        if(id==230)return new File[]{new File(root,"pocket-es-d92afeb")};
        if(PremiumVoice.is(id))return new File[]{new File(root,"supertonic3-20260511-int8")};
        if(id<100)return new File[]{VoicePacks.file(root,id),new File(root,"kokoro-v1-en8/model.int8.onnx")};
        return new File[]{VoicePacks.file(root,id)};
    }
    static boolean hasCopy(Context c,int id){if(id<0)return false;for(File f:paths(c,id))if(f.exists())return true;return false;}
    static long bytes(Context c,int id){long size=0;for(File f:paths(c,id))size+=Reader.bytes(f);return size;}
    static void erase(File f)throws IOException{
        if(!f.exists())return;
        if(f.isDirectory()){File[] children=f.listFiles();if(children==null)throw new IOException("Cannot access voice files");for(File child:children)erase(child);}
        if(!f.delete()&&f.exists())throw new IOException("Could not remove "+f.getName());
    }
    static void remove(Context c,int id)throws Exception{
        for(WorkInfo job:WorkManager.getInstance(c).getWorkInfosForUniqueWork(DownloadWork.voiceKey(id)).get(10,TimeUnit.SECONDS))
            if(!job.getState().isFinished())throw new IOException("Cancel or finish this voice download first.");
        synchronized(VoicePacks.class){synchronized(Neural.class){for(File f:paths(c,id))erase(f);}}
    }
}

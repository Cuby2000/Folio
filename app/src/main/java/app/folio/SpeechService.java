package app.folio;

import android.app.Service;
import android.content.Intent;
import android.os.*;
import java.io.*;
import java.util.concurrent.*;

/** Android may terminate this process after a fatal JNI/ONNX error without terminating the reader. */
public final class SpeechService extends Service {
    static final int RENDER=1,RESULT=2;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private Neural engine;
    private Messenger messenger;
    @Override public void onCreate(){
        super.onCreate();
        Handler main=new Handler(Looper.getMainLooper());
        engine=new Neural(this,main);
        messenger=new Messenger(new Handler(Looper.getMainLooper(),message->{
            if(message.what!=RENDER||message.replyTo==null)return false;
            final Bundle data=new Bundle(message.getData());final Messenger reply=message.replyTo;
            worker.execute(()->render(data,reply));return true;
        }));
    }
    @Override public IBinder onBind(Intent intent){return messenger.getBinder();}
    private void render(Bundle data,Messenger reply){
        String error=null;
        try{
            String text=data.getString("text","");int id=data.getInt("voice",-1);float speed=data.getFloat("speed",1f);
            if(text.isEmpty()||text.length()>100000||id<0||!Float.isFinite(speed)||speed<=0)throw new IOException("Invalid voice request");
            if(!VoicePacks.installed(getNoBackupFilesDir(),id))throw new IOException("Download this natural voice first");
            File root=new File(getCacheDir(),"speech-ipc").getCanonicalFile(),file=new File(data.getString("file","")).getCanonicalFile();
            if(!root.equals(file.getParentFile())||!file.getName().matches("clip-.*\\.pcm")||!file.isFile())throw new IOException("Invalid private speech cache file");
            Recording.Clip audio=engine.renderLocal(text,id,speed);
            if(audio.pcm.length>16000000)throw new IOException("Speech clip too long");
            try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(file)))){
                out.writeInt(audio.rate);out.writeInt(audio.pcm.length);for(short sample:audio.pcm)out.writeShort(sample);
            }
        }catch(Exception|LinkageError|OutOfMemoryError e){
            engine.recordFailure(e);error=engine.lastFailure;
        }
        try{Message result=Message.obtain(null,RESULT);Bundle out=new Bundle();if(error!=null)out.putString("error",error);result.setData(out);reply.send(result);}catch(RemoteException ignored){}
    }
    @Override public void onDestroy(){
        worker.execute(()->{if(engine!=null)engine.closeLocal();});worker.shutdown();super.onDestroy();
    }
}

package app.folio;

import android.content.*;
import android.os.*;
import java.io.*;
import java.util.concurrent.*;

/** Local IPC to a separate native-speech process. Large PCM stays in a private temporary file. */
final class SpeechClient {
    private final Context context;
    private volatile IBinder binder;
    private volatile boolean bound;
    private volatile CountDownLatch connected;
    private volatile Result pending;
    private ServiceConnection connection;
    private static final class Result {
        final CountDownLatch done=new CountDownLatch(1);
        volatile String error;
        void fail(String message){error=message;done.countDown();}
    }
    SpeechClient(Context c){context=c.getApplicationContext();}
    private void disconnected(){
        binder=null;
        CountDownLatch latch=connected;if(latch!=null)latch.countDown();
        Result result=pending;if(result!=null)result.fail("Natural speech engine stopped unexpectedly. Reopen the voice test or try another natural voice.");
    }
    private IBinder connect()throws IOException,InterruptedException{
        if(binder!=null&&binder.isBinderAlive())return binder;
        close();
        CountDownLatch latch=new CountDownLatch(1);connected=latch;
        ServiceConnection next=new ServiceConnection(){
            public void onServiceConnected(ComponentName name,IBinder service){if(connection!=this)return;binder=service;latch.countDown();}
            public void onServiceDisconnected(ComponentName name){if(connection==this)disconnected();}
            public void onBindingDied(ComponentName name){if(connection==this)disconnected();}
            public void onNullBinding(ComponentName name){if(connection==this)disconnected();}
        };
        connection=next;
        bound=context.bindService(new Intent(context,SpeechService.class),next,Context.BIND_AUTO_CREATE);
        if(!bound||!latch.await(20,TimeUnit.SECONDS)||binder==null){close();throw new IOException("Could not start the natural speech engine");}
        return binder;
    }
    Recording.Clip render(String text,int id,float speed)throws IOException{
        File dir=new File(context.getCacheDir(),"speech-ipc");
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Cannot prepare speech cache");
        File file=File.createTempFile("clip-",".pcm",dir);
        Result result=new Result();
        try{
            IBinder service=connect();pending=result;
            Messenger reply=new Messenger(new Handler(Looper.getMainLooper(),m->{
                if(m.what==SpeechService.RESULT){result.error=m.getData().getString("error");result.done.countDown();}return true;
            }));
            IBinder.DeathRecipient death=()->result.fail("Natural speech engine crashed while preparing "+Neural.name(id)+".");
            service.linkToDeath(death,0);
            try{
                Message message=Message.obtain(null,SpeechService.RENDER);message.replyTo=reply;
                Bundle data=new Bundle();data.putString("text",text);data.putInt("voice",id);data.putFloat("speed",speed);data.putString("file",file.getAbsolutePath());message.setData(data);
                new Messenger(service).send(message);
                if(!result.done.await(120,TimeUnit.SECONDS))throw new IOException("Natural speech engine timed out");
                if(result.error!=null)throw new IOException(result.error);
                try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(file)))){
                    int rate=in.readInt(),length=in.readInt();
                    if(rate<4000||rate>192000||length<=0||length>16000000||file.length()!=8L+length*2L)throw new IOException("Invalid speech engine output");
                    short[] pcm=new short[length];for(int i=0;i<length;i++)pcm[i]=in.readShort();
                    return new Recording.Clip(pcm,rate);
                }
            }finally{service.unlinkToDeath(death,0);}
        }catch(RemoteException e){close();throw new IOException("Natural speech engine disconnected",e);}
        catch(InterruptedException e){Thread.currentThread().interrupt();close();throw new InterruptedIOException("Speech interrupted");}
        catch(IOException e){close();throw e;}
        finally{pending=null;file.delete();}
    }
    void close(){
        ServiceConnection old=connection;connection=null;binder=null;
        if(bound&&old!=null)try{context.unbindService(old);}catch(IllegalArgumentException ignored){}
        bound=false;
    }
}

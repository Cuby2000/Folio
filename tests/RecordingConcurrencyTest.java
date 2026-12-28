package app.folio;
import java.io.*;
import java.nio.file.*;
import java.util.concurrent.*;

public final class RecordingConcurrencyTest {
    static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);}
    public static void main(String[] args)throws Exception{
        File dir=Files.createTempDirectory("folio-concurrent-audio").toFile();
        Recording rec=new Recording(dir,"book","Test","Single narrator · Qwen ES v1",1f,3,"layout");
        Recording.Clip clip=new Recording.Clip(new short[24000],24000);
        long ticket=Recording.epoch;
        rec.save(0,clip,ticket);
        CountDownLatch encoding=new CountDownLatch(1),release=new CountDownLatch(1);
        Recording.codec=new Recording.Codec(){
            public boolean encode(File dest,Recording.Clip input)throws IOException{
                encoding.countDown();
                try{if(!release.await(5,TimeUnit.SECONDS))throw new IOException("test timeout");}
                catch(InterruptedException e){Thread.currentThread().interrupt();throw new IOException(e);}
                return false;
            }
            public Recording.Clip decode(File source,int hz,int count)throws IOException{throw new IOException("unexpected decode");}
        };
        ExecutorService workers=Executors.newFixedThreadPool(2);
        try{
            Future<?> write=workers.submit(()->{rec.save(1,clip,ticket);return null;});
            check(encoding.await(2,TimeUnit.SECONDS),"encoder starts");
            Future<Recording.Clip> playback=workers.submit(()->rec.read(0));
            check(playback.get(2,TimeUnit.SECONDS).pcm.length==24000,"saved playback is not blocked by encoder");
            release.countDown();write.get(3,TimeUnit.SECONDS);
            check(rec.read(1)!=null,"generated audio survives");
            rec.delete();rec.save(2,clip,ticket);
            check(!rec.dir.exists(),"stale render cannot recreate deleted audio");
        }finally{release.countDown();workers.shutdownNow();Recording.codec=null;}
        System.out.println("Concurrent playback, generation persistence and deletion passed");
    }
}

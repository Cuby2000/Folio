package app.folio;
import java.io.*;
import java.nio.file.*;
import java.util.Arrays;
import java.util.concurrent.*;

public final class AllEngineRecordingTest {
    static void check(boolean yes,String label){if(!yes)throw new AssertionError(label);}
    static final class StubCodec implements Recording.Codec {
        volatile boolean fail,block;
        final CountDownLatch started=new CountDownLatch(1),release=new CountDownLatch(1);
        public boolean encode(File dest,Recording.Clip clip)throws IOException{
            if(fail)throw new IOException("Encoder unavailable");
            if(block)try{started.countDown();if(!release.await(5,TimeUnit.SECONDS))throw new IOException("Timeout");}
            catch(InterruptedException e){throw new IOException(e);}
            try(DataOutputStream out=new DataOutputStream(new FileOutputStream(dest))){
                out.writeInt(Recording.MAGIC);out.writeInt(clip.pcm.length);out.writeInt(0x4f676753);out.writeShort(clip.pcm[0]);
            }return true;
        }
        public Recording.Clip decode(File src,int rate,int frames)throws IOException{
            short[] pcm=new short[frames];
            try(DataInputStream in=new DataInputStream(new FileInputStream(src))){in.skipBytes(12);Arrays.fill(pcm,in.readShort());}
            return new Recording.Clip(pcm,rate);
        }
    }
    public static void main(String[] args)throws Exception{
        check(AudioResampling.frames(22050,22050,48000)==48000,"22.05kHz resampling");
        check(AudioResampling.frames(44100,44100,48000)==48000,"44.1kHz resampling");
        check(AudioResampling.frames(16000,16000,48000)==48000,"16kHz resampling");
        check(AudioResampling.sample(new short[]{0,1000},1,24000,48000)==500,"linear interpolation");
        check(AudioResampling.sample(new short[]{0,1000},3,24000,48000)==1000,"last audio frame");
        File root=Files.createTempDirectory("folio-all-engines").toFile();
        StubCodec codec=new StubCodec();Recording.codec=codec;
        Recording r=new Recording(root,"book","Book","Device voice",1,4,"layout");
        short[] pcm=new short[22050];Arrays.fill(pcm,(short)1234);Recording.Clip clip=new Recording.Clip(pcm,22050);
        long ticket=Recording.epoch;
        r.save(0,clip,ticket);
        check(r.compressedFrames(r.part(0))==pcm.length&&r.part(0).length()<pcm.length*2L,"non-Qwen recording uses compressor");
        check(Arrays.equals(r.read(0).pcm,pcm),"decoded original frame count");
        codec.fail=true;r.save(1,clip,ticket);check(r.compressedFrames(r.part(1))<0&&Arrays.equals(r.read(1).pcm,pcm),"encoder failure preserves raw audio");
        r.saveWords(1,new WordTiming[]{new WordTiming(0,4,0,500)},ticket);
        codec.fail=false;r.optimize(1,ticket);
        check(r.compressedFrames(r.part(1))==pcm.length&&r.read(1).words.length==1,"optimization preserves timing sidecar");
        codec.block=true;
        r.saveLive(2,clip,ticket);
        check(codec.started.await(2,TimeUnit.SECONDS),"compression is scheduled after raw audio is saved");
        check(r.compressedFrames(r.part(2))<0&&Arrays.equals(r.read(2).pcm,pcm),"live playback can read before encoder finishes");
        codec.release.countDown();
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);
        while(r.compressedFrames(r.part(2))<0&&System.nanoTime()<deadline)Thread.sleep(10);
        check(r.compressedFrames(r.part(2))==pcm.length,"live clip optimized");
        File wav=new File(root,"fallback.wav");try(OutputStream out=new FileOutputStream(wav)){r.wav(out,new int[]{0});}
        Recording.Clip wavClip=PhoneWave.read(wav);
        check(wavClip.rate==22050&&Arrays.equals(wavClip.pcm,pcm),"device WAV fallback");
        r.delete();wav.delete();root.delete();Recording.codec=null;
        System.out.println("All-engine compression, exact frame count, asynchronous live saves, fallback and timing persistence passed.");
    }
}

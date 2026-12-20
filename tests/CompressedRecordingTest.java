package app.folio;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Exercises the storage contract, using a fake codec rather than Android MediaCodec. */
public final class CompressedRecordingTest {
    static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);}
    static class Fake implements Recording.Compressor {
        public void encode(File file,Recording.Clip clip)throws IOException{
            try(DataOutputStream out=new DataOutputStream(new FileOutputStream(file))){
                out.writeInt(clip.pcm.length);out.writeShort(clip.pcm[0]);
                out.write(new byte[64]);
            }
        }
        public Recording.Clip decode(File file,int rate,int samples)throws IOException{
            try(DataInputStream in=new DataInputStream(new FileInputStream(file))){
                if(in.readInt()!=samples)throw new IOException("Sample mismatch");
                short[] pcm=new short[samples];Arrays.fill(pcm,in.readShort());return new Recording.Clip(pcm,rate);
            }
        }
    }
    public static void main(String[] args)throws Exception{
        File root=Files.createTempDirectory("folio-opus-test").toFile();
        Recording rec=new Recording(root,"book","Test","Voice",1,3,"layout").withText(Arrays.asList("Rain fell.","The rain stopped.","Quiet now."));
        short[] pcm=new short[24000];Arrays.fill(pcm,(short)123);
        Recording.Clip clip=new Recording.Clip(pcm,24000);
        long ticket=Recording.epoch;
        Recording.compressor=null;rec.save(0,clip,ticket);
        check(rec.pcm(0).isFile(),"old PCM");
        Recording.compressor=new Fake();
        rec.compressExisting(0);
        check(rec.opus(0).isFile()&&!rec.pcm(0).exists(),"legacy migration");
        File before=rec.part(1);
        rec.save(1,clip,ticket);
        check(!before.exists()&&rec.hasAudio(1),"resolve current file after compressed save");
        Files.createFile(rec.pcm(2).toPath());
        rec.save(2,clip,ticket);
        check(rec.hasAudio(2),"repair empty interrupted segment");
        check(Arrays.equals(rec.indices(),new int[]{0,1,2}),"all segments present");
        Recording reopened=new Recording(rec.dir);
        check(Arrays.equals(reopened.read(1).pcm,pcm),"reopen compressed audio");
        check("rain".equals(reopened.scene(0))&&"".equals(reopened.scene(1)),"separate scene cues");
        check(reopened.timing(1,"The rain stopped.",24000).starts.length==3,"word offsets persist");
        check(reopened.pcmBytes(reopened.indices())==144000,"decoded duration");
        ByteArrayOutputStream wav=new ByteArrayOutputStream();reopened.wav(wav,reopened.indices());
        check(wav.size()==144044,"WAV export");
        check(reopened.bytes(reopened.indices())<144000,"compact storage");
        Recording.compressor=null;reopened.delete();root.delete();
        System.out.println("Compressed storage, legacy migration, resume, timing and WAV export passed.");
    }
}

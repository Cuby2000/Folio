package app.folio;
import java.io.*;
import java.nio.file.*;
import java.util.Arrays;
public final class InvalidAudioRecoveryTest {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception{
        File root=Files.createTempDirectory("folio-recovery").toFile();
        Recording r=new Recording(root,"book","Test","Single narrator · Qwen",1,4,"layout");
        long ticket=Recording.epoch;
        short[] pcm={10,20,30,40};
        Recording.Clip clip=new Recording.Clip(pcm,24000);
        r.save(0,clip,ticket);
        Files.write(r.part(1).toPath(),new byte[0]);
        Files.write(r.part(2).toPath(),new byte[]{1,2,3});
        try(DataOutputStream out=new DataOutputStream(new FileOutputStream(r.part(3)))){out.writeInt(Recording.MAGIC);out.writeInt(100);}
        Files.write(new File(r.dir,"junk.pcm").toPath(),new byte[]{1,2});
        Files.write(new File(r.dir,"04.pcm").toPath(),new byte[]{1,2});
        Files.write(new File(r.dir,"-1.pcm").toPath(),new byte[]{1,2});
        check(Arrays.equals(r.indices(),new int[]{0}),"Only valid in-range segments counted");
        for(int i=1;i<4;i++){
            check(r.read(i)==null,"Invalid segment is eligible for regeneration");
            r.save(i,clip,ticket);
            check(Arrays.equals(r.read(i).pcm,pcm),"Regeneration repairs incomplete segment");
        }
        check(Arrays.equals(r.indices(),new int[]{0,1,2,3}),"Full recording now complete");
        check(r.bytes(r.indices())==32,"Size counts valid audio only");
        r.save(0,new Recording.Clip(new short[]{99},24000),ticket);
        check(Arrays.equals(r.read(0).pcm,pcm),"Valid existing audio is preserved");
        r.delete();r.save(0,clip,ticket);
        check(!r.dir.exists(),"Stale writer does not recreate deleted recording");
        System.out.println("Invalid audio recovery, indexing and stale writer tests passed.");
    }
}

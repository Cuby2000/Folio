package app.folio;

import java.nio.file.*;
import java.nio.*;
import java.util.*;
import java.io.*;

public class RecordingTest {
    static void check(boolean b){if(!b)throw new AssertionError();}
    static Recording version(File dir,String voice,float speed){
        return new Recording(dir,"book-123","Noapte bună",voice,speed,3,"layout");
    }
    public static void main(String[] args)throws Exception{
        File dir=Files.createTempDirectory("saved-audio").toFile();
        long ticket=Recording.epoch;
        Recording a=version(dir,"Mihai",1f),b=version(dir,"Luna",1f),c=version(dir,"Mihai",1.5f);
        check(!a.dir.equals(b.dir) && !a.dir.equals(c.dir));
        check(a.dir.equals(version(dir,"Mihai",1f).dir));
        short[] pcm=new short[22050];
        for(int i=0;i<pcm.length;i++)pcm[i]=(short)(Math.sin(i*2*Math.PI*440/22050)*30000);
        Recording.Clip clip=new Recording.Clip(pcm,22050);
        a.save(2,clip,ticket);
        a.save(0,clip,ticket);
        b.save(1,clip,ticket);
        c.save(1,clip,ticket);
        Files.write(new File(a.dir,"writing.tmp").toPath(),new byte[]{1,2});
        Recording reopened=new Recording(a.dir);
        check(reopened.title.equals("Noapte bună"));
        check(Arrays.equals(reopened.indices(),new int[]{0,2}) && reopened.read(1)==null);
        check(reopened.pcmBytes(reopened.indices())==88200);
        check(reopened.bytes(reopened.indices())>=88200);
        check(Arrays.equals(reopened.read(2).pcm,pcm));
        short[] silence=new short[22050];
        reopened.save(1,new Recording.Clip(silence,22050),ticket);
        reopened.save(1,clip,ticket);
        check(Arrays.equals(reopened.read(1).pcm,silence));
        check(Arrays.equals(reopened.indices(),new int[]{0,1,2}));
        File output=new File(args[0]);
        try(OutputStream out=new FileOutputStream(output)){reopened.wav(out,reopened.indices());}
        byte[] wav=Files.readAllBytes(output.toPath());
        check(wav.length==132344);
        ByteBuffer bytes=ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN);
        check(bytes.getInt(24)==22050 && bytes.getInt(40)==132300);
        for(int i=0;i<pcm.length*3;i++)check(bytes.getShort(44+2*i)==(i/pcm.length==1?0:pcm[i%pcm.length]));
        check(Recording.all(dir).size()==3);
        reopened.delete();
        a.save(0,clip,ticket);
        check(!a.dir.exists() && Recording.all(dir).size()==2 && b.read(1)!=null && c.read(1)!=null);
        check(output.exists());
        PhoneAudio phone=new PhoneAudio("example",b,0);
        phone.begin(24000,2,2);phone.chunk(new byte[]{-1,127,1,-128,12,0,14,0});phone.success=true;
        check(Arrays.equals(phone.clip().pcm,new short[]{0,13}));
        System.out.println("Recording persistence, resume, WAV ordering, edition separation, deletion and phone PCM passed.");
    }
}

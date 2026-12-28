package app.folio;

import java.io.*;
import java.nio.file.*;

public class AudioTimelineTest {
    static void check(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        File dir=Files.createTempDirectory("timeline").toFile();
        Recording r=new Recording(dir,"book","Book","Qwen",1,4,"layout");
        r.save(0,new Recording.Clip(new short[240000],24000),Recording.epoch);
        try(DataOutputStream out=new DataOutputStream(new FileOutputStream(r.part(2)))){
            out.writeInt(Recording.MAGIC);out.writeInt(480000);out.writeInt(0x4f676753); // synthetic Ogg header for frame-count test
        }
        AudioTimeline t=new AudioTimeline(r,null,null);
        check(t.total()==30000&&t.count==2&&t.locate(15000)==2&&t.locate(9999)==0);
        check(t.locate(10000)==2&&t.millis[2]==10000);
        r.save(1,new Recording.Clip(new short[24000],24000),Recording.epoch);
        t=new AudioTimeline(r,null,t);
        check(t.total()==31000&&t.count==3&&t.locate(10000)==1);
        check(new AudioTimeline(r,new int[]{2},t).total()==20000);
        check(AudioTimeline.clock(3723000).equals("1:02:03"));
        r.delete();dir.delete();
        System.out.println("Saved audio timeline passed");
    }
}

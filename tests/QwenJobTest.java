package app.folio;
import java.io.*;
import java.nio.file.*;
import java.util.*;
public final class QwenJobTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        File root=Files.createTempDirectory("folio-qwen-test").toFile();
        try{
            Recording rec=new Recording(root,"book","Book","Character cast · Qwen ES v1",1,5,"layout");
            rec.save(3,new Recording.Clip(new short[24000],24000),Recording.epoch);
            QwenJob job=new QwenJob(rec,Collections.emptyList(),3);
            job.scan();check(job.completed==1&&job.bytes==48000);
            int[] expected={3,4,0,1,2};
            for(int i=0;i<5;i++)check(QwenJob.index(3,i,5)==expected[i]);
            job.mark(3);check(job.completed==1);
            rec.save(4,new Recording.Clip(new short[24000],24000),Recording.epoch);
            job.mark(4);check(job.completed==2&&job.bytes==96000);
            check(QwenJob.duration(3L*3600*48000).equals("3h 00m"));
            QwenJob resumed=new QwenJob(rec,Collections.emptyList(),4);
            resumed.scan();check(resumed.completed==2);
            check(job.storedBytes==96000);
            rec.delete();
            Recording device=new Recording(root,"book","Book","Device offline",1,3,"layout");
            device.save(1,new Recording.Clip(new short[22050],22050),Recording.epoch);
            Recording reopened=new Recording(root,"book","Book","Device offline",1,3,"layout");
            QwenJob phone=new QwenJob(reopened,null,1,-1);
            phone.scan();check(phone.phone()&&phone.completed==1&&phone.bytes==44100&&phone.storedBytes==44100);
            check(reopened.hz==22050&&QwenJob.duration(phone.bytes,reopened.hz).equals("0m 01s"));
            QwenJob standard=new QwenJob(reopened,null,0,200);check(!standard.phone());
            phone.mark(1);check(phone.completed==1&&phone.storedBytes==44100);
            device.delete();
        }finally{root.delete();}
        System.out.println("Qwen audiobook job tests passed");
    }
}

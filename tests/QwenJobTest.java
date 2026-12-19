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
            rec.delete();
        }finally{root.delete();}
        System.out.println("Qwen audiobook job tests passed");
    }
}

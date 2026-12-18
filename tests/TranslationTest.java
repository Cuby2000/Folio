package app.folio;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicInteger;

public class TranslationTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        File folder=Files.createTempDirectory("translations").toFile();
        File log=new File(folder,"progress");
        List<String> source=Arrays.asList("Good morning.","2026","Thank you.");
        AtomicInteger count=new AtomicInteger();
        try{
            TranslationJob.run(log,source,s->{count.incrementAndGet();return "Buenos días.";},
                ()->count.get()==1,i->{});
            throw new AssertionError();
        }catch(CancellationException expected){}
        try(DataOutputStream out=new DataOutputStream(new FileOutputStream(log,true))){
            out.writeShort(21);out.writeByte(1);
        }
        String result=TranslationJob.run(log,source,s->{
            check(s.equals("Thank you."));count.incrementAndGet();return "Gracias.";
        },()->false,i->{});
        check(result.equals("Buenos días.\n\n2026\n\nGracias.") && count.get()==2);
        check(TranslationJob.run(log,source,s->{throw new AssertionError();},()->false,i->{}).equals(result));
        check(TranslationJob.speaker("ro")==103 && TranslationJob.speaker("es")==210 && TranslationJob.speaker("en")==200);
        Map<String,List<Recording>> versions=new HashMap<>();
        for(String[] item:new String[][]{{"a","es","Luna"},{"a","es","Sol"},{"a","ro","Mihai"},{"b","es","Luna"},{"a","en","Heart"}}){
            String group=TranslationJob.group(item[0],item[1]);
            Recording rec=new Recording(folder,item[0]+item[1],"title",item[2],1,1,"layout");
            rec.save(0,new Recording.Clip(new short[]{1,2},22050),Recording.epoch);
            versions.computeIfAbsent(group,k->new ArrayList<>()).add(rec);
        }
        check(Recording.all(folder).size()==5);
        for(Recording rec:versions.get(TranslationJob.group("a","es")))rec.delete();
        check(Recording.all(folder).size()==3);
        for(Recording rec:Recording.all(folder))check(!rec.book.equals("aes") && rec.read(0).pcm[0]==1);
        System.out.println("Translation checkpoint recovery, voice mapping and language-specific deletion passed.");
    }
}

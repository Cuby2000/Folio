package app.folio;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicInteger;

public final class TranslationResumeTest {
    static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
    public static void main(String[] args)throws Exception{
        File journal=Files.createTempFile("folio-translation",".journal").toFile();
        List<String> lines=Arrays.asList("First sentence.","Second sentence.","Third sentence.");
        AtomicInteger calls=new AtomicInteger();
        try{
            TranslationJob.run(journal,lines,s->{calls.incrementAndGet();return "T: "+s;},()->calls.get()>=2,i->{});
            throw new AssertionError("Expected cancellation");
        }catch(CancellationException expected){}
        check(calls.get()==2,"initial translations");
        // Simulate interruption in the length/payload of the next write.
        try(RandomAccessFile f=new RandomAccessFile(journal,"rw")){f.seek(f.length());f.writeShort(12);f.writeByte(65);}
        calls.set(0);
        String result=TranslationJob.run(journal,lines,s->{calls.incrementAndGet();return "T: "+s;},()->false,i->{});
        check(calls.get()==1,"reuse completed translations, repair truncated entry");
        check(result.equals("T: First sentence.\n\nT: Second sentence.\n\nT: Third sentence."),"complete result");
        calls.set(0);
        check(TranslationJob.run(journal,lines,s->{calls.incrementAndGet();return s;},()->false,i->{}).equals(result)&&calls.get()==0,"repeat is cached");
        journal.delete();
        System.out.println("Translation cancellation, truncated journal repair and resume passed.");
    }
}

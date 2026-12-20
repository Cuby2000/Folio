package app.folio;
import java.io.*;
import java.nio.file.*;
import java.util.*;
public final class SpeechTimingTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        SpeechTiming t=SpeechTiming.estimate("Rain fell. She whispered.",48000,"rain");
        check(t.starts.length==4&&t.starts[0]==0&&t.ends[0]==4);
        check(t.word(0)==0&&t.word(47999)==3);
        File file=Files.createTempFile("folio-timing",".bin").toFile();
        t.save(file);SpeechTiming r=SpeechTiming.read(file);
        check(r.samples==48000&&r.scene.equals("rain")&&!r.exact);
        check(Arrays.equals(t.starts,r.starts)&&Arrays.equals(t.ends,r.ends)&&Arrays.equals(t.at,r.at));
        check(SpeechTiming.estimate("中文",1000,"").starts.length==2);
        file.delete();System.out.println("Word offsets and independent scene metadata passed.");
    }
}

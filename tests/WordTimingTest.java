package app.folio;
import java.io.*;
import java.nio.file.*;
public final class WordTimingTest{
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        WordTiming[] words=WordTiming.match("¡La noche tranquila!",new String[]{" La"," no","che"," tranquila"},new float[]{0,.2f,.3f,.5f},new float[]{.2f,.1f,.2f,.5f},24000,24000);
        check(words.length==3&&words[1].start==4&&words[1].end==9);
        check(WordTiming.at(words,8000)==words[1]);
        File f=Files.createTempFile("word-timing",".bin").toFile();WordTiming.write(f,words);check(WordTiming.read(f).length==3);f.delete();
        check(WordTiming.match("esto no coincide",new String[]{" otro"},new float[]{0},new float[]{1},24000,24000).length==0);
        System.out.println("Word timing mapping passed");
    }
}

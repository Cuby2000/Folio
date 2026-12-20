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
        WordTiming[] letters=WordTiming.match("Hi",new String[]{" H","i"},new float[]{0,.2f},new float[]{.2f,.2f},24000,12000);
        check(letters[0].detail(5000).start==1&&letters[0].detail(20).end==1);
        check(words[1].detail(8000)==words[1]);
        WordTiming.write(f,letters);check(WordTiming.read(f)[0].detail(5000).start==1);f.delete();
        try(DataOutputStream out=new DataOutputStream(new FileOutputStream(f))){
            for(int i:new int[]{1,1,0,2,0,3600})out.writeInt(i);
        }
        check(WordTiming.read(f)[0].end==2);f.delete();
        System.out.println("Word timing mapping passed");
    }
}

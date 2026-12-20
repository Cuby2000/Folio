package app.folio;
import java.util.*;
import java.io.*;
public final class AmbienceTimelineTest {
    static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    static String id(SoundScenes.Track t){return t==null?"":t.id;}
    public static void main(String[] args)throws Exception{
        List<String> lines=Arrays.asList("Rain fell outside.","She spoke.","He answered.","The rain stopped.","Quiet.","They entered a cafe.","Hello.","Goodbye.");
        AmbienceTimeline t=AmbienceTimeline.compile(lines);
        check(t.cues.size()==2,"two sparse spans");
        check(t.cues.get(0).start==0&&t.cues.get(0).end==3,"stop at exact sentence boundary");
        check(id(t.at(1)).equals("rain")&&t.at(3)==null&&id(t.at(7)).equals("cafe"),"seek and dialogue");
        for(int i=0;i<lines.size();i++)check(id(t.at(i)).equals(id(SoundScenes.choose(lines,i,false))),"matches context detector");
        File dir=java.nio.file.Files.createTempDirectory("folio-cues").toFile();
        File path=AmbienceTimeline.file(dir,"layout-a");
        t.write(path,"layout-a");
        AmbienceTimeline loaded=AmbienceTimeline.read(path,"layout-a",lines.size());
        check(id(loaded.at(7)).equals("cafe")&&loaded.at(4)==null,"persisted replay");
        check(path.length()<200,"compact cue file");
        try{AmbienceTimeline.read(path,"layout-b",lines.size());throw new AssertionError("stale cue accepted");}catch(IOException expected){}
        path.delete();dir.delete();
        System.out.println("Ambience timeline tests passed");
    }
}

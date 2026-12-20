package app.folio;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Sparse, versioned cue sheet. Positions are source sentence boundaries, never baked-in audio.
 * The same cues work for any voice, playback speed, or partial saved recording. */
final class AmbienceTimeline {
    private static final int MAGIC=0x46414D31,VERSION=1;
    static final class Cue {
        final int start,end;
        final SoundScenes.Track track;
        Cue(int start,int end,SoundScenes.Track track){this.start=start;this.end=end;this.track=track;}
    }
    final int total;
    final List<Cue> cues;
    AmbienceTimeline(int total,List<Cue> cues){this.total=total;this.cues=Collections.unmodifiableList(new ArrayList<>(cues));}
    static AmbienceTimeline empty(int total){return new AmbienceTimeline(total,Collections.emptyList());}
    static AmbienceTimeline compile(List<String> lines){
        ArrayList<Cue> out=new ArrayList<>();
        SoundScenes.Track remembered=null,active=null;
        int last=-100,start=0;
        for(int i=0;i<lines.size();i++){
            String line=SoundScenes.normalized(lines.get(i));
            if(SoundScenes.RESET.matcher(line).find()){remembered=null;last=-100;}
            else if(!SoundScenes.UNREAL.matcher(line).find()){
                SoundScenes.Track match=SoundScenes.choose(Collections.singletonList(lines.get(i)),0,false);
                if(match!=null){remembered=match;last=i;}
            }
            SoundScenes.Track next=i-last<=5?remembered:null;
            if(next!=active){
                if(active!=null)out.add(new Cue(start,i,active));
                start=i;active=next;
            }
        }
        if(active!=null)out.add(new Cue(start,lines.size(),active));
        return new AmbienceTimeline(lines.size(),out);
    }
    SoundScenes.Track at(int sentence){
        if(sentence<0||sentence>=total)return null;
        int low=0,high=cues.size()-1;
        while(low<=high){
            int mid=(low+high)>>>1;Cue cue=cues.get(mid);
            if(sentence<cue.start)high=mid-1;
            else if(sentence>=cue.end)low=mid+1;
            else return cue.track;
        }
        return null;
    }
    static File file(File folder,String layout){return new File(folder,"ambience-"+layout+".cues");}
    static AmbienceTimeline loadOrBuild(File folder,String layout,List<String> lines){
        File target=file(folder,layout);
        try{return read(target,layout,lines.size());}catch(IOException|RuntimeException ignored){}
        AmbienceTimeline result=compile(lines);
        try{result.write(target,layout);}catch(IOException|RuntimeException ignored){}
        return result;
    }
    void write(File target,String layout)throws IOException{
        File tmp=File.createTempFile("ambience-",".tmp",target.getParentFile());
        try{
            try(FileOutputStream raw=new FileOutputStream(tmp);DataOutputStream out=new DataOutputStream(new BufferedOutputStream(raw))){
                out.writeInt(MAGIC);out.writeInt(VERSION);out.writeUTF(layout);out.writeInt(total);out.writeInt(cues.size());
                for(Cue cue:cues){out.writeInt(cue.start);out.writeInt(cue.end);out.writeUTF(cue.track.id);}
                out.flush();raw.getFD().sync();
            }
            Files.move(tmp.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
        }finally{tmp.delete();}
    }
    static AmbienceTimeline read(File file,String layout,int total)throws IOException{
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(file)))){
            if(in.readInt()!=MAGIC||in.readInt()!=VERSION||!layout.equals(in.readUTF())||in.readInt()!=total)throw new IOException("Stale ambience cues");
            int count=in.readInt();if(count<0||count>total)throw new IOException("Invalid cue count");
            ArrayList<Cue> cues=new ArrayList<>();int previous=0;
            for(int i=0;i<count;i++){
                int start=in.readInt(),end=in.readInt();String id=in.readUTF();SoundScenes.Track track=null;
                for(SoundScenes.Track candidate:SoundScenes.TRACKS)if(candidate.id.equals(id)){track=candidate;break;}
                if(start<previous||end<=start||end>total||track==null)throw new IOException("Invalid ambience cue");
                cues.add(new Cue(start,end,track));previous=end;
            }
            if(in.read()!=-1)throw new IOException("Unexpected cue data");
            return new AmbienceTimeline(total,cues);
        }
    }
}

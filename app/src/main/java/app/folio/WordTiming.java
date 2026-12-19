package app.folio;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import java.text.Normalizer;

/** Recognized token timestamps mapped to original book UTF-16 offsets. */
final class WordTiming {
    final int start,end,frame,until;
    WordTiming(int start,int end,int frame,int until){this.start=start;this.end=end;this.frame=frame;this.until=until;}
    static final Pattern WORD=Pattern.compile("[\\p{L}\\p{M}\\p{N}]+(?:['’][\\p{L}\\p{M}]+)*");
    static String key(String s){return Normalizer.normalize(s.toLowerCase(Locale.ROOT),Normalizer.Form.NFD).replaceAll("\\p{M}+","");}
    static WordTiming[] match(String original,String[] tokens,float[] times,float[] durations,int rate,int frames){
        if(tokens==null||times==null||tokens.length==0||tokens.length!=times.length)return new WordTiming[0];
        StringBuilder transcript=new StringBuilder();ArrayList<Integer> owners=new ArrayList<>();
        for(int i=0;i<tokens.length;i++){String token=tokens[i].replace("▁"," ").replace("Ġ"," ");for(int j=0;j<token.length();j++)owners.add(i);transcript.append(token);}
        ArrayList<String> words=new ArrayList<>();ArrayList<int[]> ranges=new ArrayList<>();Matcher m=WORD.matcher(transcript);
        while(m.find()){int a=owners.get(m.start()),b=owners.get(m.end()-1);float start=times[a],end=durations!=null&&b<durations.length&&durations[b]>0?times[b]+durations[b]:b+1<times.length?times[b+1]:frames/(float)rate;
            if(!Float.isFinite(start)||!Float.isFinite(end)||start<0||end<=start)continue;
            int from=Math.round(start*rate),to=Math.min(frames,Math.round(end*rate));if(from>=to)continue;
            words.add(key(m.group()));ranges.add(new int[]{from,to});}
        ArrayList<WordTiming> result=new ArrayList<>();m=WORD.matcher(original);int cursor=0,total=0,last=0;
        while(m.find()){total++;String word=key(m.group());int found=-1;
            for(int i=cursor;i<Math.min(cursor+4,words.size());i++)if(words.get(i).equals(word)){found=i;break;}
            if(found<0)continue;int[] t=ranges.get(found);cursor=found+1;
            if(t[0]<last)continue;last=t[0];result.add(new WordTiming(m.start(),m.end(),t[0],t[1]));}
        if(result.size()*10<total*7)return new WordTiming[0];
        return result.toArray(new WordTiming[0]);
    }
    static WordTiming at(WordTiming[] words,long frame){
        int low=0,high=words.length-1,best=-1;while(low<=high){int mid=(low+high)>>>1;if(words[mid].frame<=frame){best=mid;low=mid+1;}else high=mid-1;}
        return best>=0&&frame<words[best].until?words[best]:null;
    }
    static void write(File file,WordTiming[] words)throws IOException{
        File temp=new File(file+".tmp");try{try(DataOutputStream out=new DataOutputStream(new FileOutputStream(temp))){out.writeInt(1);out.writeInt(words.length);for(WordTiming w:words){out.writeInt(w.start);out.writeInt(w.end);out.writeInt(w.frame);out.writeInt(w.until);}}Files.move(temp.toPath(),file.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}finally{temp.delete();}
    }
    static WordTiming[] read(File file){
        try(DataInputStream in=new DataInputStream(new FileInputStream(file))){if(in.readInt()!=1)return new WordTiming[0];int count=in.readInt();if(count<0||count>10000)return new WordTiming[0];WordTiming[] out=new WordTiming[count];for(int i=0;i<count;i++)out[i]=new WordTiming(in.readInt(),in.readInt(),in.readInt(),in.readInt());return out;}catch(IOException e){return new WordTiming[0];}
    }
}

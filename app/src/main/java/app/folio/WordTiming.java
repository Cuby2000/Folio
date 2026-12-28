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
    private WordTiming[] letters;
    WordTiming detail(long frame){
        WordTiming letter=letters==null?null:at(letters,frame);
        return letter==null?this:letter;
    }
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
            words.add(key(m.group()));ranges.add(new int[]{from,to,m.start(),m.end()});}
        ArrayList<WordTiming> result=new ArrayList<>();m=WORD.matcher(original);int cursor=0,total=0,last=0;
        while(m.find()){total++;String word=key(m.group());int found=-1;
            for(int i=cursor;i<Math.min(cursor+4,words.size());i++)if(words.get(i).equals(word)){found=i;break;}
            if(found<0)continue;int[] t=ranges.get(found);cursor=found+1;
            if(t[0]<last)continue;last=t[0];WordTiming match=new WordTiming(m.start(),m.end(),t[0],t[1]);
            result.add(match);
            // Use only complete, individually timed character tokens. Never interpolate.
            if(!m.group().equalsIgnoreCase(transcript.substring(t[2],t[3])))continue;
            ArrayList<WordTiming> details=new ArrayList<>();
            int lastFrame=-1;
            for(int j=t[2];j<t[3];){
                int token=owners.get(j),len=Character.charCount(transcript.codePointAt(j));
                String piece=tokens[token].replace("▁"," ").replace("Ġ"," ").trim();
                if(!piece.equals(transcript.substring(j,j+len))||durations==null||token>=durations.length)break;
                int a=Math.round(times[token]*rate),b=Math.round((times[token]+durations[token])*rate);
                if(a<lastFrame||a<t[0]||b<=a||b>t[1])break;
                int offset=m.start()+j-t[2];details.add(new WordTiming(offset,offset+len,a,b));
                lastFrame=b;j+=len;
                if(j==t[3]&&details.size()>1)match.letters=details.toArray(new WordTiming[0]);
            }}
        if(result.size()*10<total*7)return new WordTiming[0];
        return result.toArray(new WordTiming[0]);
    }
    static WordTiming at(WordTiming[] words,long frame){
        int low=0,high=words.length-1,best=-1;while(low<=high){int mid=(low+high)>>>1;if(words[mid].frame<=frame){best=mid;low=mid+1;}else high=mid-1;}
        return best>=0&&frame<words[best].until?words[best]:null;
    }
    private void writeTo(DataOutputStream out)throws IOException{
        out.writeInt(start);out.writeInt(end);out.writeInt(frame);out.writeInt(until);
    }
    static void write(File file,WordTiming[] words)throws IOException{
        File temp=new File(file+".tmp");
        try{
            try(DataOutputStream out=new DataOutputStream(new FileOutputStream(temp))){
                out.writeInt(2);out.writeInt(words.length);
                for(WordTiming w:words){
                    w.writeTo(out);out.writeInt(w.letters==null?0:w.letters.length);
                    if(w.letters!=null)for(WordTiming letter:w.letters)letter.writeTo(out);
                }
            }
            Files.move(temp.toPath(),file.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{temp.delete();}
    }
    static WordTiming[] read(File file){
        try(DataInputStream in=new DataInputStream(new FileInputStream(file))){
            int version=in.readInt();
            if(version==1||version==2)return readArray(in,version==2);
        }catch(IOException ignored){}
        return new WordTiming[0];
    }
    private static WordTiming[] readArray(DataInputStream in,boolean details)throws IOException{
        int count=in.readInt();if(count<0||count>10000)throw new IOException("Invalid timing count");
        WordTiming[] out=new WordTiming[count];
        for(int i=0;i<count;i++){
            out[i]=new WordTiming(in.readInt(),in.readInt(),in.readInt(),in.readInt());
            if(details)out[i].letters=readArray(in,false);
        }
        return out;
    }
}

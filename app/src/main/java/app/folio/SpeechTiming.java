package app.folio;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

/** Character ranges and audio-clock offsets; approximate unless the speech engine supplies alignment. */
final class SpeechTiming {
    static final int VERSION=1;
    static final Pattern WORD=Pattern.compile("[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}]|[\\p{L}\\p{N}]+(?:['’][\\p{L}\\p{N}]+)*");
    final int samples;
    final int[] starts,ends,at;
    final String scene;
    final boolean exact;
    SpeechTiming(int samples,int[] starts,int[] ends,int[] at,String scene,boolean exact){
        this.samples=samples;this.starts=starts;this.ends=ends;this.at=at;this.scene=scene;this.exact=exact;
    }
    static SpeechTiming estimate(String text,int samples,String scene){
        Matcher m=WORD.matcher(text==null?"":text);
        List<Integer> a=new ArrayList<>(),b=new ArrayList<>(),weights=new ArrayList<>();
        long weight=0;
        while(m.find()){
            a.add(m.start());b.add(m.end());int w=Math.max(2,m.group().codePointCount(0,m.group().length())+2);
            weights.add(w);weight+=w;
        }
        int[] starts=new int[a.size()],ends=new int[a.size()],at=new int[a.size()];
        long elapsed=0;
        for(int i=0;i<a.size();i++){starts[i]=a.get(i);ends[i]=b.get(i);at[i]=(int)(elapsed*samples/Math.max(1,weight));elapsed+=weights.get(i);}
        return new SpeechTiming(samples,starts,ends,at,scene==null?"":scene,false);
    }
    int word(int sample){
        if(at.length==0)return -1;
        int i=Arrays.binarySearch(at,Math.max(0,sample));
        return i>=0?i:Math.max(0,-i-2);
    }
    void save(File file)throws IOException{
        File temp=new File(file.getPath()+".tmp");
        try{
            try(FileOutputStream fos=new FileOutputStream(temp);DataOutputStream out=new DataOutputStream(fos)){
                out.writeInt(VERSION);out.writeInt(samples);out.writeUTF(scene);out.writeBoolean(exact);out.writeInt(at.length);
                for(int i=0;i<at.length;i++){out.writeInt(starts[i]);out.writeInt(ends[i]);out.writeInt(at[i]);}
                out.flush();fos.getFD().sync();
            }
            Files.move(temp.toPath(),file.toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
        }finally{temp.delete();}
    }
    static SpeechTiming read(File file)throws IOException{
        try(DataInputStream in=new DataInputStream(new FileInputStream(file))){
            if(in.readInt()!=VERSION)throw new IOException("Timing version");
            int samples=in.readInt();String scene=in.readUTF();boolean exact=in.readBoolean();int n=in.readInt();
            if(samples<=0||n<0||n>100000)throw new IOException("Invalid timing");
            int[] a=new int[n],b=new int[n],at=new int[n];
            for(int i=0;i<n;i++){a[i]=in.readInt();b[i]=in.readInt();at[i]=in.readInt();if(a[i]<0||b[i]<a[i]||at[i]<0||at[i]>samples||(i>0&&at[i]<at[i-1]))throw new IOException("Invalid word offset");}
            return new SpeechTiming(samples,a,b,at,scene,exact);
        }
    }
}

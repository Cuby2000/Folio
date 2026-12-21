package app.folio;

import java.io.*;
import java.nio.file.*;
import java.util.*;

public final class GeneratedPreviewCacheTest {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    static GeneratedPreviewCache.Audio loadOrRender(File root,String key,int[] count)throws IOException{
        GeneratedPreviewCache.Audio hit=GeneratedPreviewCache.read(root,key);
        if(hit!=null)return hit;
        count[0]++;short[] pcm=new short[24000];
        for(int i=0;i<pcm.length;i++)pcm[i]=(short)(Math.sin(i*.05)*12000);
        GeneratedPreviewCache.Audio generated=new GeneratedPreviewCache.Audio(24000,pcm);
        GeneratedPreviewCache.save(root,key,generated);return generated;
    }
    public static void main(String[] args)throws Exception{
        File root=Files.createTempDirectory("folio-generated-samples").toFile();
        try{
            int[] count={0};
            String first=GeneratedPreviewCache.key("engine","voice-a","text","1.0","0");
            String second=GeneratedPreviewCache.key("engine","voice-b","text","1.0","0");
            String pace=GeneratedPreviewCache.key("engine","voice-a","text","1.2","0");
            String mood=GeneratedPreviewCache.key("engine","voice-a","text","1.0","1");
            String passage=GeneratedPreviewCache.key("engine","voice-a","other passage","1.0","0");
            check(new HashSet<>(Arrays.asList(first,second,pace,mood,passage)).size()==5,"Different voice/text/settings must not collide");
            check(!GeneratedPreviewCache.key("a","b").equals(GeneratedPreviewCache.key("a\u0000b")),"Key must be unambiguous");
            check(!GeneratedPreviewCache.key("a",null).equals(GeneratedPreviewCache.key("a","")),"Null and empty direction differ");
            GeneratedPreviewCache.Audio original=loadOrRender(root,first,count);
            loadOrRender(root,second,count);
            GeneratedPreviewCache.Audio replay=loadOrRender(root,first,count);
            check(count[0]==2,"Switching back to voice A synthesized it again");
            check(original.rate==replay.rate&&Arrays.equals(original.pcm,replay.pcm),"Saved playback changed samples");
            // This new path object reads the same on-disk audio with no in-memory cache.
            check(loadOrRender(new File(root.getPath()),first,count).pcm.length==24000&&count[0]==2,"Reopened preview was not reused");
            File f=GeneratedPreviewCache.file(root,first);
            try(RandomAccessFile corrupt=new RandomAccessFile(f,"rw")){corrupt.seek(24);corrupt.writeInt(0xDEADBEEF);}
            check(GeneratedPreviewCache.read(root,first)==null&&!f.exists(),"Corrupt audio accepted");
            loadOrRender(root,first,count);check(count[0]==3,"Corruption did not trigger fresh generation");
            try(RandomAccessFile truncated=new RandomAccessFile(f,"rw")){truncated.setLength(19);}
            check(GeneratedPreviewCache.read(root,first)==null,"Truncated audio accepted");
            // Sparse stand-ins exercise eviction without generating minutes of audio.
            File oldest=GeneratedPreviewCache.file(root,GeneratedPreviewCache.key("oldest"));
            File newer=GeneratedPreviewCache.file(root,GeneratedPreviewCache.key("newer"));
            try(RandomAccessFile out=new RandomAccessFile(oldest,"rw")){out.setLength(75_000_000);}
            try(RandomAccessFile out=new RandomAccessFile(newer,"rw")){out.setLength(75_000_000);}
            oldest.setLastModified(1000);newer.setLastModified(2000);
            loadOrRender(root,first,count);
            check(!oldest.exists()&&newer.exists(),"LRU did not evict oldest sample");
            check(GeneratedPreviewCache.read(root,first)!=null,"New sample lost while trimming");
            check(root.listFiles(x->x.getName().endsWith(".part")).length==0,"Temporary audio left behind");
            System.out.println("Generated preview cache: replay, switching voices, restart, key separation, integrity and eviction passed");
        }finally{for(File f:root.listFiles())f.delete();root.delete();}
    }
}

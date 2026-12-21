package app.folio;
import java.io.*;
import java.nio.file.*;
import java.util.*;

public class DemoAudioStoreTest {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    static void save(File root,String key,int sample)throws Exception{
        GeneratedPreviewCache.save(root,key,new GeneratedPreviewCache.Audio(24000,new short[]{(short)sample,2,3}),DemoAudioStore.BUDGET);
    }
    static void delete(File f){File[] children=f.listFiles();if(children!=null)for(File c:children)delete(c);f.delete();}
    public static void main(String[] args)throws Exception{
        File root=Files.createTempDirectory("folio-comparison-test").toFile();
        try{
            File demo=new File(root,"demo-audio"),books=new File(root,"books"),library=new File(root,"generated-preview");
            String key=GeneratedPreviewCache.key("supertonic","demo"),k2=GeneratedPreviewCache.key("kokoro","demo"),k3=GeneratedPreviewCache.key("qwen","demo");
            save(books,key,99);save(library,key,88);
            DemoAudioStore store=new DemoAudioStore(demo,"en");
            File old=store.active();save(old,key,1);
            File cancelled=store.stage();save(cancelled,key,2);store.discard(cancelled);
            check(store.active().equals(old)&&GeneratedPreviewCache.read(old,key).pcm[0]==1,"Cancelled generation deleted saved audio");
            File next=store.stage();save(next,key,3);save(next,k2,4);save(next,k3,5);
            check(store.active().equals(old),"Staged data replaced previous audio before completion");
            store.publish(next);
            File reopened=new DemoAudioStore(demo,"en").active();
            check(reopened.equals(next)&&!old.exists(),"New generation not persisted");
            check(GeneratedPreviewCache.read(reopened,key).pcm[0]==3&&GeneratedPreviewCache.read(reopened,k2).pcm[0]==4&&GeneratedPreviewCache.read(reopened,k3).pcm[0]==5,"All three samples not saved");
            check(GeneratedPreviewCache.read(books,key).pcm[0]==99&&GeneratedPreviewCache.read(library,key).pcm[0]==88,"Book or library audio altered");
            check(!new DemoAudioStore(demo,"es").active().equals(reopened),"Language caches collided");
            System.out.println("Demo replay after restart, three-model atomic replacement, cancel and book/library isolation passed");
        }finally{delete(root);}
    }
}

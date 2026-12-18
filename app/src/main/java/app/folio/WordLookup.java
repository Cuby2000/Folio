package app.folio;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** One lookup path for both the full dictionary and inline word definitions. */
final class WordLookup {
    static final class Result {
        final String text,sourceWord;final boolean offline;
        Result(String text,String sourceWord,boolean offline){this.text=text;this.sourceWord=sourceWord;this.offline=offline;}
    }
    static String clean(String selected){
        if(selected==null)return "";
        return selected.trim().replaceAll("^[^\\p{L}\\p{M}]+|[^\\p{L}\\p{M}]+$","").replaceAll("\\s+"," ");
    }
    static boolean valid(String word){return word.length()<=80&&word.matches("[\\p{L}\\p{M}][\\p{L}\\p{M}’' -]*");}
    static File cache(Context context,String lang,String word){
        String key="definition-v2\n"+lang+"\n"+word;
        return new File(new File(context.getFilesDir(),"dictionary"),UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8))+".txt");
    }
    static String cached(Context c,String lang,String word){
        File f=cache(c,lang,word);
        if(!f.isFile()||f.length()>100000)return null;
        try{String text=new String(Files.readAllBytes(f.toPath()),StandardCharsets.UTF_8);return text.trim().isEmpty()?null:text;}catch(IOException ignored){return null;}
    }
    static Result find(Context c,String lang,String word)throws Exception{
        if(!Languages.dictionarySupported(lang)||!valid(word))return null;
        String lower=word.toLowerCase(Locale.ROOT);
        String[] choices=word.equals(lower)?new String[]{word}:new String[]{word,lower};
        for(String candidate:choices){
            String result=DictionaryPack.lookup(c,lang,candidate);
            if(result==null)result=cached(c,lang,candidate);
            if(result!=null)return new Result(result,candidate,true);
        }
        for(String candidate:choices){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            String result=DictionaryScreen.fetch(lang,candidate);
            if(result==null)continue;
            File f=cache(c,lang,candidate),dir=f.getParentFile();
            try{
                dir.mkdirs();File temp=File.createTempFile("entry-",".tmp",dir);
                try{Files.write(temp.toPath(),result.getBytes(StandardCharsets.UTF_8));Files.move(temp.toPath(),f.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}finally{temp.delete();}
            }catch(IOException ignored){}
            return new Result(result,candidate,false);
        }
        return null;
    }
}

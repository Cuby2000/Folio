package app.folio;

import android.content.Context;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.common.model.RemoteModelManager;
import com.google.mlkit.nl.translate.*;
import java.util.concurrent.TimeUnit;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** One lookup path for both the full dictionary and inline word definitions. */
final class WordLookup {
    static final class Result {
        final String text,sourceWord,sourceLang;final boolean offline;
        Result(String text,String sourceWord,boolean offline,String sourceLang){this.text=text;this.sourceWord=sourceWord;this.offline=offline;this.sourceLang=sourceLang;}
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
    // Bilingual dictionary packs contain English glosses. Translate them only when the
    // existing ML Kit model is already on the phone; a lookup must never start a download.
    static String bilingualGloss(String code,String english)throws InterruptedIOException{
        String original="English Wiktionary definition (CC BY-SA):\n"+english;
        if(!TranslateLanguage.getAllLanguages().contains(code)||english.length()>6000)return original;
        try{
            TranslateRemoteModel model=new TranslateRemoteModel.Builder(code).build();
            if(!Tasks.await(RemoteModelManager.getInstance().isModelDownloaded(model),3,TimeUnit.SECONDS))return original;
            TranslatorOptions options=new TranslatorOptions.Builder().setSourceLanguage("en").setTargetLanguage(code).build();
            try(Translator translator=Translation.getClient(options)){
                String translated=Tasks.await(translator.translate(english),20,TimeUnit.SECONDS);
                if(translated!=null&&!translated.trim().isEmpty())return translated+"\n\n"+original;
            }
        }catch(InterruptedException e){Thread.currentThread().interrupt();throw new InterruptedIOException();}
        catch(Exception unavailable){/* Preserve the genuine English gloss if translation fails. */}
        return original;
    }
    static Result find(Context c,String lang,String word)throws Exception{
        if(!Languages.dictionarySupported(lang)||!valid(word))return null;
        String lower=word.toLowerCase(Locale.ROOT);
        String[] choices=word.equals(lower)?new String[]{word}:new String[]{word,lower};
        for(String candidate:choices){
            String result=DictionaryPack.lookup(c,lang,candidate);
            if(result!=null){
                boolean bilingual=DictionaryPack.bilingual(lang);
                return new Result(bilingual?bilingualGloss(lang,result):result,candidate,true,bilingual?"en":lang);
            }
            result=cached(c,lang,candidate);
            if(result!=null)return new Result(result,candidate,true,lang);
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
            return new Result(result,candidate,false,lang);
        }
        return null;
    }
}

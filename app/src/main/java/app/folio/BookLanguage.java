package app.folio;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.nl.languageid.LanguageIdentification;
import com.google.mlkit.nl.languageid.LanguageIdentifier;
import java.util.concurrent.TimeUnit;

/** Runs only on the existing book-open worker. Never sends the book to a server. */
final class BookLanguage {
    static String detect(String text){
        int n=text.length();
        if(n<100)return "";
        int start=n>20000?n/4:0;
        String sample=text.substring(start,Math.min(n,start+6000));
        LanguageIdentifier detector=null;
        try{
            detector=LanguageIdentification.getClient();
            String lang=Tasks.await(detector.identifyLanguage(sample),8,TimeUnit.SECONDS);
            return lang!=null&&!lang.equals("und")?lang:"";
        }catch(Exception e){return "";}
        finally{if(detector!=null)detector.close();}
    }
}

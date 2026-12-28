package app.folio;
import android.content.Context;
import android.content.res.Configuration;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.nl.translate.*;
import com.google.mlkit.common.model.DownloadConditions;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.*;
import java.util.regex.*;
import org.json.*;

/** Translates only known interface strings, never book or note contents. */
final class UiTranslation {
    private static volatile Map<String,String> map=Collections.emptyMap();
    private static volatile String loaded="";
    static boolean supported(String code){return code!=null&&!code.equals("en")&&TranslateLanguage.getAllLanguages().contains(code);}
    static boolean builtIn(String code){return Arrays.asList("en","es","fr","ro").contains(code);}
    private static File file(Context c,String code){return new File(c.getNoBackupFilesDir(),"ui-language-v1-"+code+".json");}
    static boolean ready(Context c,String code){return supported(code)&&file(c,code).isFile();}
    static boolean active(){return !loaded.isEmpty();}
    static String loadedCode(){return loaded;}
    static String text(String value){String s=map.get(value);return s==null?value:s;}
    static synchronized void load(Context c,String code){
        if(code.equals(loaded)&&Ui.prefs().getBoolean("machineInterface",false))return;
        map=Collections.emptyMap();loaded="";
        if(!ready(c,code)||!Ui.prefs().getBoolean("machineInterface",false))return;
        try{
            JSONObject obj=new JSONObject(new String(Files.readAllBytes(file(c,code).toPath()),StandardCharsets.UTF_8));
            Map<String,String> values=new HashMap<>();
            for(Iterator<String> it=obj.keys();it.hasNext();){String key=it.next();values.put(key,obj.getString(key));}
            map=Collections.unmodifiableMap(values);loaded=code;
        }catch(Exception ignored){}
    }
    static final Pattern PROTECTED=Pattern.compile("%(?:\\d+\\$)?[-#+ 0,(<]*\\d*(?:\\.\\d+)?[tT]?[a-zA-Z%]|%|https?://\\S+|\\r?\\n");
    static String segment(Translator t,String value)throws Exception{
        int start=0,end=value.length();
        while(start<end&&Character.isWhitespace(value.charAt(start)))start++;
        while(end>start&&Character.isWhitespace(value.charAt(end-1)))end--;
        String core=value.substring(start,end);
        if(core.isEmpty()||!core.matches("(?s).*\\p{L}.*"))return value;
        String result=Tasks.await(t.translate(core),45,TimeUnit.SECONDS);
        return value.substring(0,start)+result.trim()+value.substring(end);
    }
    static String template(Translator t,String value)throws Exception{
        Matcher m=PROTECTED.matcher(value);int start=0;StringBuilder out=new StringBuilder();
        while(m.find()){out.append(segment(t,value.substring(start,m.start()))).append(m.group());start=m.end();}
        out.append(segment(t,value.substring(start)));return out.toString();
    }
    static final String[] COMMON={"Home","Library","Discover","Settings","Downloads","Voices","Voice","Speed","Read Along","Chapters","More","For You","In progress","Favorites","Unread","Finished","Continue Listening","Generate Audio","Listen Now","Stop generation","Resume generation","Current chapter","Narrator","Characters","Play sample","Change voice","Preview","Reading tools","App language","Default voice","Offline languages","Backup and restore","Appearance","Dictionary","Search this book","Reading history","Notes and highlights","Bookmarks","Saved audio","Ultra Natural audiobook","Voice library","Voice demo","Audiobook settings","Cancel","Close","Done","Save","Importing your book","Importing your books","Read file","Extract text","Save book and cover","Find chapters and open book","Finish document","Search characters or voices","All speakers","Customized","Automatic assignment"};
    static void install(Context c,String code,BooleanSupplier stopped,IntConsumer progress)throws Exception{
        if(!supported(code))throw new IOException("Interface translation unavailable");
        if(c.getNoBackupFilesDir().getUsableSpace()<100000000L)throw new IOException("Free at least 100 MB for translation");
        LinkedHashSet<String> source=new LinkedHashSet<>(Arrays.asList(COMMON));
        try(BufferedReader in=new BufferedReader(new InputStreamReader(c.getAssets().open("ui_phrases.json"),StandardCharsets.UTF_8))){StringBuilder json=new StringBuilder();for(String line;(line=in.readLine())!=null;)json.append(line);JSONArray entries=new JSONArray(json.toString());for(int i=0;i<entries.length();i++)source.add(entries.getString(i));}
        Configuration cfg=new Configuration();cfg.setLocale(Locale.ENGLISH);Context en=c.createConfigurationContext(cfg);
        for(java.lang.reflect.Field field:R.string.class.getFields()){
            if(field.getName().equals("folio_revision")||field.getName().equals("app_name"))continue;
            try{String s=en.getString(field.getInt(null));if(!s.isEmpty()&&s.length()<2000)source.add(s);}catch(Exception ignored){}
        }
        File target=file(c,code),temp=new File(target.getPath()+".tmp");JSONObject result=new JSONObject();
        TranslatorOptions options=new TranslatorOptions.Builder().setSourceLanguage("en").setTargetLanguage(code).build();
        try(Translator translator=Translation.getClient(options)){
            Tasks.await(translator.downloadModelIfNeeded(new DownloadConditions.Builder().build()),10,TimeUnit.MINUTES);
            int done=0;
            for(String value:source){
                if(stopped.getAsBoolean()||Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                result.put(value,template(translator,value));progress.accept(Math.min(99,++done*99/Math.max(1,source.size())));
            }
            try(FileOutputStream out=new FileOutputStream(temp)){out.write(result.toString().getBytes(StandardCharsets.UTF_8));out.getFD().sync();}
            Files.move(temp.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
        }finally{temp.delete();}
    }
}

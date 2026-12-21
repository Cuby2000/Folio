package app.folio;

import java.net.URLEncoder;
import java.io.UnsupportedEncodingException;
import java.util.*;

/** Prefer native Wiktionary editions. For other languages use verified English-Wiktionary
 * headword subsets (English glosses); never fetch the enormous all-language dump. */
final class DictionarySources {
    private static final Set<String> NATIVE=new HashSet<>(Arrays.asList(
        "en","es","fr","de","ru","zh","pl","ja","nl","ko","pt","it","th","ku","el","tr","id","ms","vi","cs"));
    private static final Map<String,String> ENGLISH=new LinkedHashMap<>();
    static {
        ENGLISH.put("ar","Arabic");ENGLISH.put("ca","Catalan");ENGLISH.put("cy","Welsh");ENGLISH.put("da","Danish");
        ENGLISH.put("fa","Persian");ENGLISH.put("hi","Hindi");ENGLISH.put("hu","Hungarian");ENGLISH.put("is","Icelandic");
        ENGLISH.put("ka","Georgian");ENGLISH.put("kk","Kazakh");ENGLISH.put("lb","Luxembourgish");ENGLISH.put("lv","Latvian");
        ENGLISH.put("ne","Nepali");ENGLISH.put("no","Norwegian Bokmål");ENGLISH.put("ro","Romanian");
        ENGLISH.put("sk","Slovak");ENGLISH.put("sl","Slovene");ENGLISH.put("sv","Swedish");ENGLISH.put("sw","Swahili");ENGLISH.put("uk","Ukrainian");
    }
    static boolean bilingual(String code){return ENGLISH.containsKey(code);}
    static boolean available(String code){return NATIVE.contains(code)||bilingual(code);}
    static String subsetPage(String code){
        String name=ENGLISH.get(code);if(name==null)throw new IllegalArgumentException("Unknown dictionary");
        try{return "https://kaikki.org/dictionary/"+URLEncoder.encode(name,"UTF-8").replace("+","%20")+"/index.html";}
        catch(UnsupportedEncodingException impossible){throw new AssertionError(impossible);}
    }
    static boolean matches(String code,String entryCode){return code.equals(entryCode)||"no".equals(code)&&"nb".equals(entryCode);}
}

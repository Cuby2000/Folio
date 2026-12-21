package app.folio;

import java.util.*;
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModelIdentifier;
import static app.folio.Reader.tr;

final class Languages {
    // Established Wiktionary editions. The corresponding live service determines actual coverage.
    static final String DICTIONARIES="en es fr de ro ar it pt ru zh ja ko nl pl uk el tr he fa hi bn ur id ms vi th sv no da fi cs sk hu bg sr hr sl lt lv lb et ca eu gl af sw ta te ml mr gu kn ne si my km lo ka hy az kk uz mn be mk sq is ga cy eo la sa tl ku simple";
    static List<String> dictionaryCodes(){return ordered(Arrays.asList(DICTIONARIES.split(" ")),Ui.preferred().getLanguage());}
    static List<String> translations(){return ordered(com.google.mlkit.nl.translate.TranslateLanguage.getAllLanguages(),Ui.preferred().getLanguage());}
    static List<String> ordered(Collection<String> codes,String preferred){
        ArrayList<String> result=new ArrayList<>(new LinkedHashSet<>(codes));
        result.sort(Comparator.comparing(Languages::label,String.CASE_INSENSITIVE_ORDER));
        for(String value:new ArrayList<>(result))if(value.equals(preferred)){result.remove(value);result.add(0,value);break;}
        return result;
    }
    static String label(String code){
        if("simple".equals(code))return "Simple English";
        Locale locale=Locale.forLanguageTag(code);
        return locale.getDisplayName(Ui.locale());
    }
    static String[] labels(List<String> codes){String[] labels=new String[codes.size()];for(int i=0;i<labels.length;i++)labels[i]=label(codes.get(i));return labels;}
    static int preferredIndex(List<String> codes,String desired){int i=codes.indexOf(desired);if(i<0)i=codes.indexOf(Ui.preferred().getLanguage());return Math.max(0,i);}
    private static List<String> inkCache;
    static synchronized List<String> handwriting(){
        if(inkCache!=null)return new ArrayList<>(inkCache);
        Set<String> tags=new LinkedHashSet<>();
        // Enumerate Android locale languages, then ask the installed ML Kit SDK for supported models.
        Set<String> candidates=new HashSet<>(Arrays.asList(Locale.getISOLanguages()));
        for(Locale l:Locale.getAvailableLocales())candidates.add(l.getLanguage());
        candidates.add(Ui.preferred().getLanguage());
        for(String code:candidates){
            if(code.isEmpty())continue;
            try{
                for(DigitalInkRecognitionModelIdentifier id:DigitalInkRecognitionModelIdentifier.forLanguageSubtag(code)){
                    String tag=id.getLanguageTag();
                    if(!tag.contains("-x-")&&!tag.contains("gesture")&&!tag.contains("autodraw")&&!tag.contains("shapes"))tags.add(tag);
                }
            }catch(Exception ignored){}
        }
        if(tags.isEmpty()){tags.add("en-US");tags.add("es-ES");}
        String phone=Ui.phone().toLanguageTag();
        List<String> ordered=ordered(tags,phone);
        if(!ordered.contains(phone))for(String tag:new ArrayList<>(ordered))if(Locale.forLanguageTag(tag).getLanguage().equals(Ui.preferred().getLanguage())){ordered.remove(tag);ordered.add(0,tag);break;}
        inkCache=new ArrayList<>(ordered);return ordered;
    }
    static boolean dictionarySupported(String code){return Arrays.asList(DICTIONARIES.split(" ")).contains(code);}
    static String defaultDictionary(String preferred){return dictionarySupported(preferred)?preferred:dictionarySupported(Ui.preferred().getLanguage())?Ui.preferred().getLanguage():"en";}
}

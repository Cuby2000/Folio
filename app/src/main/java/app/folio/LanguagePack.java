package app.folio;

import android.content.Context;
import java.util.*;

/** The setup list is built from exposed Folio voice IDs, not Android's locale list. */
final class LanguagePack {
    static final String ULTRA_NATURAL_LABEL="Ultra Natural Voices";
    static final String[] POPULAR={"en","es","fr","de","ar","pt","it","zh","ja","ko","hi","ru","ro","tr","nl","pl","uk","id","vi"};
    static Map<String,LinkedHashSet<Integer>> voices(){
        Map<String,LinkedHashSet<Integer>> map=new LinkedHashMap<>();
        for(int id:NaturalVoices.IDS)add(map,NaturalVoices.language(id),id);
        for(int id:VoicePacks.IDS)add(map,id==103?"ro":"es",id);
        for(int id=200;id<220;id++)add(map,PremiumVoice.lang(id),id);
        add(map,"es",230);
        for(Catalog pack:Catalog.packs.values())for(int i=0;i<pack.count;i++)add(map,pack.locale.getLanguage(),pack.base+i);
        return map;
    }
    private static void add(Map<String,LinkedHashSet<Integer>> map,String code,int id){
        if(code==null||code.isEmpty()||code.equals("und"))return;
        map.computeIfAbsent(code,k->new LinkedHashSet<>()).add(id);
    }
    static String nativeName(String code){
        Locale l=Locale.forLanguageTag(code);String s=l.getDisplayLanguage(l);
        if(s.isEmpty())return code;
        int first=s.codePointAt(0);
        return new String(Character.toChars(Character.toTitleCase(first)))+s.substring(Character.charCount(first));
    }
    static String englishName(String code){return Locale.forLanguageTag(code).getDisplayLanguage(Locale.ENGLISH);}
    static List<String> codes(){
        Map<String,LinkedHashSet<Integer>> available=voices();
        ArrayList<String> list=new ArrayList<>();
        for(String code:POPULAR)if(available.containsKey(code))list.add(code);
        ArrayList<String> rest=new ArrayList<>(available.keySet());rest.removeAll(list);
        rest.sort(Comparator.comparing(LanguagePack::englishName,String.CASE_INSENSITIVE_ORDER));
        list.addAll(rest);return list;
    }
    static List<Integer> models(String code){
        Map<Integer,Integer> unique=new LinkedHashMap<>();
        Set<Integer> ids=voices().get(code);
        if(ids!=null)for(int id:ids)unique.putIfAbsent(VoicePacks.pack(id),id);
        return new ArrayList<>(unique.values());
    }
    static int count(String code){Set<Integer> ids=voices().get(code);return ids==null?0:ids.size();}
    static boolean translation(String code){return Languages.translations().contains(code);}
    static boolean dictionary(String code){return DictionaryPack.available(code);}
    static long missingVoiceBytes(Context c,String code){
        long bytes=0;for(int id:models(code))if(!Neural.assetsReady(c,id))bytes+=VoicePacks.size(id);return bytes;
    }
    static void enqueue(Context c,String code){
        Ui.prefs().edit().remove("pack.removed."+code).apply();
        for(int id:models(code))DownloadWork.voice(c,id);
        if(dictionary(code)&&!DictionaryPack.installed(c,code))DownloadWork.dictionary(c,code);
        if(translation(code))DownloadWork.language(c,code,"en".equals(code)?"es":"en");
    }
    static boolean removed(String code){return Ui.prefs().getBoolean("pack.removed."+code,false);}
    static boolean shared(int id,String code){int key=VoicePacks.pack(id);for(Map.Entry<String,LinkedHashSet<Integer>> entry:voices().entrySet())if(!code.equals(entry.getKey()))for(int other:entry.getValue())if(VoicePacks.pack(other)==key)return true;return false;}
    static void prepareDefaults(Context c){
        if(Ui.prefs().getBoolean("defaultFullPacks.v1",false))return;
        for(String code:new String[]{"en","es"})if(!removed(code)){
            for(int id:models(code))DownloadWork.defaultPackVoice(c,id);
            if(dictionary(code))DownloadWork.defaultPackDictionary(c,code);
        }
        if(!removed("en")&&!removed("es"))DownloadWork.defaultPackTranslation(c);
        Ui.prefs().edit().putBoolean("defaultFullPacks.v1",true).apply();
    }
    static boolean included(String code){return "en".equals(code)||"es".equals(code);}
}

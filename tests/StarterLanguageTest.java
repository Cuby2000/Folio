package app.folio;

import java.util.*;

public final class StarterLanguageTest {
    static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    static String lang(int id){
        if(id==103)return "ro";
        if(id<100)return NaturalVoices.language(id);
        Catalog pack=Catalog.of(id);return pack==null?"":pack.locale.getLanguage();
    }
    public static void main(String[] args){
        for(String code:Arrays.asList("en","es")){
            check(!SetupRules.needsStarterOffer(code),code+" should skip download prompt");
            check(SetupRules.starterVoices(code).isEmpty(),code+" should not queue a starter voice");
        }
        Set<String> codes=new TreeSet<>(Arrays.asList("ro","zh","hi","fr","it","pt","ja"));
        for(Catalog p:Catalog.packs.values())codes.add(p.locale.getLanguage());
        codes.removeAll(Arrays.asList("en","es"));
        for(String code:codes){
            List<Integer> voices=SetupRules.starterVoices(code);
            check(SetupRules.needsStarterOffer(code),code+" should offer resources");
            check(voices.size()<=2,code+" queues too many voices");
            check(new HashSet<>(voices).size()==voices.size(),code+" duplicate voice");
            for(int id:voices)check(lang(id).equals(code),code+" got a wrong-language voice: "+id);
        }
        for(String code:Arrays.asList("fr","de","it","hi","zh","pt","ru","sr")){
            check(SetupRules.starterVoices(code).size()==2,code+" should have two starters");
        }
        check(SetupRules.starterVoices("ar").size()==1,"Arabic has one standard model in this catalog");
        check(SetupRules.starterVoices("ro").size()==1,"Romanian has one standard model in this catalog");
        check(SetupRules.starterVoices("ja").isEmpty(),"Don't install unsupported Japanese voices");
        for(String code:Arrays.asList("hi","zh","it","pt")){
            List<Integer> voices=SetupRules.starterVoices(code);
            check(voices.get(0)<100&&voices.get(1)<100,code+" should use shared Kokoro model");
            check(!NaturalVoices.gender(voices.get(0)).equals(NaturalVoices.gender(voices.get(1))),code+" should offer a different voice type");
        }
        for(String code:Arrays.asList("fr","de","zh","pt"))check(DictionarySources.available(code)&&!DictionarySources.bilingual(code),"Native dictionary "+code);
        for(String code:Arrays.asList("ro","ar","hi","uk","no"))check(DictionarySources.available(code)&&DictionarySources.bilingual(code),"Bilingual dictionary "+code);
        check(DictionarySources.subsetPage("ro").equals("https://kaikki.org/dictionary/Romanian/index.html"),"Romanian source");
        check(DictionarySources.subsetPage("no").contains("Norwegian%20Bokm%C3%A5l"),"Norwegian encoded URL");
        check(DictionarySources.matches("no","nb")&&!DictionarySources.matches("ro","en"),"Entry language matching");
        System.out.println("Starter language rules passed for "+codes.size()+" non-English/Spanish languages");
    }
}

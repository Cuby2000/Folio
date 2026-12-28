package app.folio;

import java.util.*;

final class SetupRules {
    static int narrator(Locale locale){
        switch(locale.getLanguage()){
            case "en":return 200;
            case "es":return 210;
            case "pt":return 42;
            case "it":return 35;
            case "ro":return 103;
            case "fr":return 30;
            case "hi":return 31;
            case "zh":return 45;
            default:return Catalog.recommended(locale.getLanguage());
        }
    }
    // English and Spanish are included; other languages get a small opt-in starter selection.
    static boolean needsStarterOffer(String code){return !"en".equals(code)&&!"es".equals(code);}
    static List<Integer> starterVoices(String code){
        ArrayList<Integer> result=new ArrayList<>();
        if(!needsStarterOffer(code))return result;
        int first=narrator(Locale.forLanguageTag(code));
        if(first<0)return result;
        result.add(first);
        // A second speaker in the same model costs no additional download.
        if(first<100){
            for(int pass=0;pass<2;pass++)for(int id:NaturalVoices.IDS)
                if(id!=first&&code.equals(NaturalVoices.language(id))&&(pass==1||!NaturalVoices.gender(id).equals(NaturalVoices.gender(first)))){result.add(id);return result;}
        }
        Catalog primary=Catalog.of(first);
        if(primary!=null&&primary.count>1){result.add(first==primary.base?first+1:primary.base);return result;}
        // Prefer a normal, single-speaker Piper model over a huge multi-speaker collection.
        ArrayList<Catalog> candidates=new ArrayList<>();
        for(Catalog pack:Catalog.packs.values())
            if(pack!=primary&&code.equals(pack.locale.getLanguage())&&!(first==30&&pack.key.contains("-siwis-")))candidates.add(pack);
        candidates.sort(Comparator.comparingInt((Catalog pack)->pack.count==1?0:1)
            .thenComparingInt(pack->pack.key.endsWith("-medium")?0:1).thenComparingInt(pack->pack.bytes));
        if(!candidates.isEmpty())result.add(candidates.get(0).base);
        return result;
    }
    static boolean supported(String name){
        if(name==null || name.startsWith("."))return false;
        int dot=name.lastIndexOf('.');
        if(dot<1)return false;
        switch(name.substring(dot+1).toLowerCase(Locale.ROOT)){
            case "pdf":case "epub":case "txt":case "md":case "markdown":
            case "docx":case "odt":case "html":case "htm":return true;
            default:return false;
        }
    }
}

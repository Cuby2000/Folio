package app.folio;

import java.util.*;
import java.util.function.IntPredicate;

/** Quality tiers are editorial preferences. Equal-quality models compete on
 * speaker count only for dialogue. Never fetch a model during selection. */
final class VoicePolicy {
    static String language(int id){
        if(id<0)return "";
        if(QwenVoices.is(id))return QwenVoices.language(id);
        if(id<100)return NaturalVoices.language(id);
        if(id<104)return id==103?"ro":"es";
        if(id==230)return "es";
        if(id>=200&&id<220)return id<210?"en":"es";
        Catalog pack=Catalog.of(id);
        return pack==null?"":pack.locale.getLanguage();
    }
    private static int quality(int id){
        if(QwenVoices.is(id))return 1; // large CPU model, prefer explicit selection
        if(id>=200&&id<=230)return 5; // native Pocket Spanish, Supertonic EN/ES
        if(id<100)return 4; // curated multilingual Kokoro speakers
        if(id<104)return 2;
        String key=Catalog.of(id).key;
        return key.endsWith("-high")?4:key.endsWith("-medium")?3:key.endsWith("-low")?2:1;
    }
    static List<Integer> models(String lang){
        List<Integer> result=new ArrayList<>();
        if(lang.equals("es")){result.add(230);result.add(210);}
        if(lang.equals("en"))result.add(200);
        int kokoro=NaturalVoices.preferred(lang);
        if(kokoro>=0)result.add(kokoro);
        if(lang.equals("es")){result.add(100);result.add(102);}
        if(lang.equals("ro"))result.add(103);
        for(Catalog c:Catalog.packs.values())if(c.locale.getLanguage().equals(lang))result.add(c.base);
        int qwen=QwenVoices.preferred(lang);
        if(qwen>=0)result.add(qwen);
        return result;
    }
    private static List<Integer> voices(int id){
        if(QwenVoices.is(id))return QwenVoices.voices(id);
        List<Integer> ids=new ArrayList<>();
        if(id<100){
            for(int v:NaturalVoices.IDS)if(language(v).equals(language(id)))ids.add(v);
        }else{
            int base=id,count=1;
            if(id>=10000){base=Catalog.of(id).base;count=Catalog.of(id).count;}
            else if(id==100||id==101){base=100;count=2;}
            else if(id>=200&&id<220){base=id/10*10;count=10;}
            for(int i=0;i<count;i++)ids.add(base+i);
        }
        return ids;
    }
    static int select(String lang,boolean cast,Integer explicit,IntPredicate installed){
        if(explicit!=null&&(explicit==-1||(!language(explicit).isEmpty()&&installed.test(explicit))))return explicit;
        int best=-1;
        for(int id:models(lang)){
            if(!installed.test(id))continue;
            if(best<0||quality(id)>quality(best)||cast&&quality(id)==quality(best)
                    &&voices(id).size()>voices(best).size())best=id;
        }
        return best;
    }
    private static boolean piper(int id){return id>=10000||id>=100&&id<=103;}
    static List<Integer> pool(int narrator,IntPredicate installed){
        List<Integer> ids=voices(narrator);
        ids.remove(Integer.valueOf(narrator));
        ids.add(0,narrator);
        if(piper(narrator))for(int id:models(language(narrator)))
            if(piper(id)&&!ids.contains(id)&&installed.test(id))ids.addAll(voices(id));
        return ids;
    }
    static int optional(String lang,int narrator,IntPredicate installed){
        int best=-1;
        for(int id:models(lang)){
            if(narrator>=0&&(!piper(narrator)||!piper(id))||installed.test(id))continue;
            if(best<0||voices(id).size()>voices(best).size()
                ||voices(id).size()==voices(best).size()&&quality(id)>quality(best))best=id;
        }
        return best;
    }
}

package app.folio;

import java.util.*;

/** Explicit engine-qualified voice references. Never confuse Qwen id 210 with Supertonic id 210. */
final class ModelVoices {
    static final int SUPER=0,KOKORO=1,QWEN=2;
    static final String[] MODELS={"Supertonic","Kokoro","Qwen"};
    private static final int[] BASE={3100,3200,3300};
    static int encode(int model,int raw){return BASE[model]+(model==KOKORO?raw:raw-200);}
    static int model(int ref){for(int i=0;i<BASE.length;i++)if(ref>=BASE[i]&&ref<BASE[i]+100)return i;return -1;}
    static int raw(int ref){int m=model(ref);return m<0?-1:ref-BASE[m]+(m==KOKORO?0:200);}
    static int legacy(int id){for(int raw:Director.selectable)if(raw==id)return encode(QWEN,id);return -1;}
    static int normalized(int ref){return model(ref)>=0?ref:legacy(ref);}
    static String engine(int ref){int m=model(ref);return m<0?"Unknown":MODELS[m];}
    static List<Integer> options(int model,String lang){
        List<Integer> ids=new ArrayList<>();
        if(model==SUPER&&("en".equals(lang)||"es".equals(lang))){
            int start="es".equals(lang)?210:200;for(int i=0;i<10;i++)ids.add(encode(SUPER,start+i));
        }else if(model==KOKORO){
            for(int id:NaturalVoices.IDS)if(lang.equals(NaturalVoices.language(id)))ids.add(encode(KOKORO,id));
        }else if(model==QWEN&&Director.supports(lang)){
            for(int id:Director.selectable)ids.add(encode(QWEN,id));
        }
        return ids;
    }
    static boolean supports(int model,String lang){return !options(model,lang).isEmpty();}
    static boolean valid(int ref,String lang){return model(ref)>=0&&options(model(ref),lang).contains(ref);}
    static List<Integer> supported(String lang){List<Integer> out=new ArrayList<>();for(int m=0;m<MODELS.length;m++)if(supports(m,lang))out.add(m);return out;}
    static String gender(int ref){
        int m=model(ref),id=raw(ref);
        if(m==KOKORO)return NaturalVoices.gender(id);
        if(m==SUPER||m==QWEN)return (m==SUPER?(id-200)%10<5:id<215)?"Female":"Male";
        return "";
    }
    static String name(int ref){
        int id=raw(ref);switch(model(ref)){
            case QWEN:return Director.displayVoice(id);
            case KOKORO:return NaturalVoices.name(id);
            case SUPER:int j=(id-200)%10;return (id>=210?"Spanish":"English")+" · "+(j<5?"F"+(j+1):"M"+(j-4));
            default:return "Automatic";
        }
    }
    static String label(int ref){return name(ref)+" · "+engine(ref)+(gender(ref).isEmpty()?"":" · "+gender(ref));}
    static int partRef(Cast.Part part){
        if(part.direction!=null)return encode(QWEN,part.voice);
        if(part.voice<100)return encode(KOKORO,part.voice);
        if(part.voice>=200&&part.voice<220)return encode(SUPER,part.voice);
        return -1;
    }
    /** A deterministic same-language, same-gender suggestion; not a voice clone or a measured timbre match. */
    static List<Integer> similar(int source,int target,String lang){
        List<Integer> ids=new ArrayList<>(options(target,lang));
        String gender=gender(source);
        ids.sort(Comparator.comparingInt((Integer id)->gender.equals(gender(id))?0:1));
        return ids;
    }
    static int preferred(int model,String lang,int source,String role){
        if(model(source)==model&&valid(source,lang))return source;
        List<Integer> ranked=similar(source,model,lang);
        if(ranked.isEmpty())return -1;
        String sex=gender(source);List<Integer> matched=new ArrayList<>();for(int id:ranked)if(sex.equals(gender(id)))matched.add(id);
        if(matched.isEmpty())matched=ranked;
        return matched.get(Math.floorMod(role.hashCode(),matched.size()));
    }
    static Cast.Part withRef(Cast.Part part,int ref,String lang){
        if(!valid(ref,lang))return part;
        Cast.Part copy=Director.withVoice(part,raw(ref));copy.language=lang;
        if(model(ref)==QWEN){if(copy.direction==null)copy.direction="Speak natural "+Director.languageName(lang)+". Use clear pronunciation and natural conversational emotion.";}
        else copy.direction=null;
        return copy;
    }
    static void applyOverrides(List<List<Cast.Part>> plan,Map<String,Integer> choices,String lang){
        for(int i=0;i<plan.size();i++){
            List<Cast.Part> row=new ArrayList<>();for(Cast.Part part:plan.get(i)){
                int ref=normalized(choices.getOrDefault(part.character,-1));row.add(valid(ref,lang)?withRef(part,ref,lang):part);
            }plan.set(i,row);
        }
    }
    static List<Cast.Part> demo(List<String> lines,String lang,int model,int mood,int strength,Map<String,Integer> overrides){
        if(!supports(model,lang))return Collections.emptyList();
        List<List<Cast.Part>> plan=model==QWEN?Director.multilingualCast(lines,lang,false):Cast.plan(lines,lang,false);
        if(model==QWEN)Director.plan(plan,mood,strength);
        List<Cast.Part> out=new ArrayList<>();Map<String,Integer> assigned=new HashMap<>();
        for(List<Cast.Part> line:plan)for(Cast.Part p:line){
            int source=partRef(p);
            int ref=overrides.getOrDefault(p.character,-1);
            if(model(ref)!=model||!valid(ref,lang))ref=assigned.computeIfAbsent(p.character,role->preferred(model,lang,source,role));
            if(ref>=0)out.add(withRef(p,ref,lang));
        }
        return out;
    }
    static String sample(String lang){return "hi".equals(lang)?"सुबह बहुत शांत थी। उसने खिड़की खोली और हल्की हवा महसूस करके मुस्कराई।":Director.sample(lang);}
}

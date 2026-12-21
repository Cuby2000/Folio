package app.folio;
import java.util.*;

public class ModelVoicesTest {
    static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    public static void main(String[] args){
        int superRef=ModelVoices.encode(ModelVoices.SUPER,210),qwenRef=ModelVoices.encode(ModelVoices.QWEN,210);
        check(superRef!=qwenRef,"Ambiguous engine IDs");
        check(ModelVoices.raw(superRef)==210&&ModelVoices.raw(qwenRef)==210,"Raw voice ID not preserved");
        check(ModelVoices.normalized(210)==qwenRef,"Legacy Qwen assignment not migrated");
        for(String lang:new String[]{"en","es"}){
            List<String> lines=Arrays.asList((lang.equals("en")?Cast.EN_TEXT:Cast.ES_TEXT).split("\\n\\n"));
            check(ModelVoices.supported(lang).size()==3,"Expected three engines for "+lang);
            for(int model:ModelVoices.supported(lang)){
                List<Cast.Part> first=ModelVoices.demo(lines,lang,model,0,72,Collections.emptyMap());
                List<Cast.Part> second=ModelVoices.demo(lines,lang,model,0,72,Collections.emptyMap());
                check(!first.isEmpty()&&first.size()==second.size(),"Missing or unstable demo");
                StringBuilder signature=new StringBuilder();
                for(int i=0;i<first.size();i++){
                    Cast.Part a=first.get(i),b=second.get(i);int ref=ModelVoices.partRef(a);
                    check(ModelVoices.model(ref)==model&&ModelVoices.valid(ref,lang),"Wrong engine or voice language");
                    check(a.voice==b.voice&&a.text.equals(b.text)&&Objects.equals(a.direction,b.direction)&&a.context.equals(b.context),"Repeat plan changed");
                    signature.append(a.text);
                    check((a.direction!=null)==(model==ModelVoices.QWEN),"Incorrect native engine path");
                }
                Cast.Part original=first.get(0);int replacement=ModelVoices.options(model,lang).get(0);
                List<Cast.Part> custom=ModelVoices.demo(lines,lang,model,0,72,Collections.singletonMap(original.character,replacement));
                for(Cast.Part a:custom)if(a.character.equals(original.character))check(ModelVoices.partRef(a)==replacement,"Override ignored");
                for(int other:ModelVoices.supported(lang)){
                    int near=ModelVoices.similar(ModelVoices.partRef(original),other,lang).get(0);
                    check(ModelVoices.gender(near).equals(ModelVoices.gender(ModelVoices.partRef(original))),"Similar voice not ranked first");
                    Cast.Part swap=ModelVoices.withRef(original,near,lang);
                    check(ModelVoices.partRef(swap)==near&&swap.text.equals(original.text),"Cross-engine swap incorrect");
                }
            }
        }
        check(ModelVoices.supported("hi").equals(Collections.singletonList(ModelVoices.KOKORO)),"Hindi coverage incorrect");
        check(ModelVoices.supported("ja").equals(Collections.singletonList(ModelVoices.QWEN)),"Japanese coverage incorrect");
        System.out.println("Three model plans, stable IDs, language coverage, saved assignments and compatible cross-model suggestions passed");
    }
}

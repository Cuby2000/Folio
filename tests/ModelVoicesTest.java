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
        for(int size:new int[]{2,9,10,16}){
            List<String> lines=new ArrayList<>();
            lines.add("Night fell.");
            for(int i=0;i<size;i++)lines.add("Person"+(char)('a'+i)+" said, “Yes.”");
            lines.add("Person"+(char)('a'+size-1)+" said, “Again.”");
            List<Cast.Part> sample=ModelVoices.demo(lines,"en",0,0,72,Collections.emptyMap());
            List<List<Cast.Part>> book=ModelVoices.plan(lines,"en",0,false,0,72,Collections.emptyMap());
            Set<Integer> voices=new HashSet<>();
            Map<String,String> unique=new HashMap<>();
            int index=0;
            for(List<Cast.Part> row:book)for(Cast.Part p:row){
                Cast.Part test=sample.get(index++);
                check(p.voice==test.voice&&p.pitch==test.pitch&&p.pace==test.pace,"Test/book mismatch");
                if(p.character.equals("Narrator"))continue;
                check(p.voice!=200,"Narrator reused");
                voices.add(p.voice);
                unique.put(p.character,p.voice+"/"+p.pitch+"/"+p.pace);
            }
            check(voices.size()==Math.min(size,9),"Base voice allocation");
            check(new HashSet<>(unique.values()).size()==size,"Repeated variations");
            check(sample.get(sample.size()-1).pitch==1,"Frequent speaker should have a base voice");
        }
        check(ModelVoices.best("en",true,m->false)==-1,"Unavailable model");
        check(ModelVoices.best("en",true,m->m!=2)==1,"Tie breaker");
        check(ModelVoices.best("en",false,m->true)==2,"Qwen preference");
        System.out.println("Three model plans, stable IDs, language coverage, saved assignments and compatible cross-model suggestions passed");
    }
}

package app.folio;
import java.util.*;
public final class QwenModeTest {
    static void check(boolean yes){if(!yes)throw new AssertionError();}
    public static void main(String[] args){
        List<String> lines=Arrays.asList("Mara susurró: «Tengo miedo».","Leo exclamó: «¡Lo conseguimos!»","La noche era tranquila.");
        List<List<Cast.Part>> single=Director.singleNarrator(lines);
        Director.plan(single,0,72);
        for(int i=0;i<lines.size();i++){
            check(single.get(i).size()==1);
            Cast.Part part=single.get(i).get(0);
            check(part.text.equals(lines.get(i))&&part.character.equals("Narrator")&&part.voice==210&&part.direction!=null);
        }
        check(Director.speaker(single.get(0).get(0).voice).equals(Director.speaker(single.get(1).get(0).voice)));
        for(String lang:Director.LANGUAGES){
            check(Director.supports(lang));
            for(boolean one:new boolean[]{true,false}){
                List<List<Cast.Part>> plan=Director.multilingualCast(Arrays.asList(Director.sample(lang)),lang,one);
                Director.plan(plan,0,72);
                for(List<Cast.Part> row:plan)for(Cast.Part p:row){
                    check(p.language.equals(lang)&&p.voice>=210&&p.voice<=219&&p.direction!=null);
                    check(p.direction.startsWith("Speak natural "+Director.languageName(lang)));
                    check(Director.withVoice(p,216).language.equals(lang));
                }
            }
        }
        check(!Director.supports("ar")&&!Director.supports("ro")&&Director.supports("pt-BR"));
        System.out.println("Qwen multilingual modes passed");
    }
}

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
        System.out.println("Qwen single narrator mode passed");
    }
}

package app.folio;
import java.util.*;

public final class SoundScenesTest {
    static void check(boolean value,String label){if(!value)throw new AssertionError(label);}
    static String pick(boolean music,String... lines){
        SoundScenes.Track t=SoundScenes.choose(Arrays.asList(lines),lines.length-1,music);
        return t==null?"":t.id;
    }
    public static void main(String[] args){
        check(pick(false,"Rain fell outside.","She looked at the window.").equals("rain"),"recent rain");
        check(pick(false,"La lluvia caía.","Él abrió el libro.").equals("rain"),"Spanish rain");
        check(pick(false,"Se acerca la tormenta.").equals("rain"),"Spanish demo");
        check(pick(false,"The fire crackled in the fireplace.").equals("fire"),"fire");
        check(pick(false,"Entraron en la cafetería.").equals("cafe"),"Spanish cafe");
        check(pick(false,"The beach was deserted.").equals("ocean"),"beach");
        check(pick(false,"Caminaban por el bosque.").equals("forest"),"forest");
        check(pick(false,"Los grillos cantaban.").equals("pond"),"night");
        check(pick(true,"Sintió una profunda tristeza.").isEmpty(),"no classical music");
        check(pick(true,"Celebraron con alegría.").isEmpty(),"no classical music for joy");
        check(pick(false,"He opened a book.").isEmpty(),"neutral silence");
        check(pick(true,"She turned the page.").isEmpty(),"neutral music silence");
        check(pick(false,"It was raining.","The rain stopped.").isEmpty(),"scene ends");
        check(pick(false,"Rain fell.","One.","Two.","Three.","Four.","Five.","Six.").isEmpty(),"stale cue expires");
        check(pick(false,"Rain fell.","They entered a cafe.").equals("cafe"),"recent scene priority");
        check(SoundScenes.choose(Arrays.asList("Neutral text.","Rain fell."),0,false)==null,"no future spoilers");
        check(SoundScenes.TRACKS.length==13,"catalog size");
        check(pick(false,"People talking nearby.").equals("crowd"),"crowd");
        check(pick(false,"Birds chirping.").equals("birds"),"birds");
        check(pick(false,"Thunder rumbled.").equals("thunder"),"thunder");
        check(pick(false,"The river flowed.").equals("stream"),"stream");
        check(pick(false,"He imagined rain.").isEmpty(),"hypothetical silence");
        check(pick(false,"Mara said hello. Leo answered.").isEmpty(),"dialogue alone is silent");
        check(pick(false,"They entered a cafe.","Mara said hello.").equals("cafe"),"dialogue inherits setting");
        check(pick(false,"They entered a cafe.","They left the cafe.").isEmpty(),"scene exit");
        for(SoundScenes.Track t:SoundScenes.TRACKS)check(t.source().startsWith("https://commons.wikimedia.org/wiki/File:")&&t.licenseUrl().startsWith("https://"),"credits");
        System.out.println("Sound scene checks passed");
    }
}

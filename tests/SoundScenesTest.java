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
        check(pick(true,"Sintió una profunda tristeza.").isEmpty(),"music disabled");
        check(pick(true,"Celebraron con alegría.").isEmpty(),"no music");
        check(pick(false,"The train rattled along the tracks.").equals("train"),"train ride");
        check(pick(false,"A babbling brook ran past the house.").equals("stream"),"running water");
        check(pick(false,"Cars passed on the busy city street.").equals("street"),"street");
        check(pick(false,"He opened a book.").isEmpty(),"neutral silence");
        check(pick(true,"She turned the page.").isEmpty(),"neutral music silence");
        check(pick(false,"It was raining.","The rain stopped.").isEmpty(),"scene ends");
        check(pick(false,"Rain fell.","One.","Two.","Three.","Four.","Five.","Six.").isEmpty(),"stale cue expires");
        check(pick(false,"Rain fell.","They entered a cafe.").equals("cafe"),"recent scene priority");
        check(SoundScenes.choose(Arrays.asList("Neutral text.","Rain fell."),0,false)==null,"no future spoilers");
        check(pick(false,"They sat by the fireplace.","The fire went out.").isEmpty(),"fire ended");
        check(pick(false,"La lluvia caía.","Dejó de llover.").isEmpty(),"Spanish rain ended");
        check(pick(false,"There was no rain that day.").isEmpty(),"negated rain");
        check(pick(false,"It was raining.","The next morning she opened a book.").isEmpty(),"time jump");
        check(pick(false,"The train rattled.","They got off the train.").isEmpty(),"train ended");
        check(SoundScenes.TRACKS.length==10,"catalog size");
        for(SoundScenes.Track t:SoundScenes.TRACKS)check(t.source().startsWith("https://commons.wikimedia.org/wiki/File:")&&t.licenseUrl().startsWith("https://"),"credits");
        System.out.println("Sound scene checks passed");
    }
}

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
        String[][] multilingual={
            {"Il pleuvait dehors.","rain"},{"Es regnete vor dem Fenster.","rain"},
            {"La pioggia cadeva, pioveva forte.","rain"},{"Estava chovendo lá fora.","rain"},
            {"Шёл дождь за окном.","rain"},{"雨が降っていた。","rain"},
            {"窗外下雨了。","rain"},{"비가 내리고 있었다.","rain"},
            {"Ploua afară.","rain"},{"هطل المطر خارج المنزل.","rain"},
            {"Vögel zwitscherten im Garten.","birds"},{"海浪拍打着岸边。","ocean"},
            {"暖炉のそばに座った。","fire"},{"기차가 달렸다.","train"}
        };
        for(String[] sample:multilingual)check(pick(false,sample[0]).equals(sample[1]),sample[0]);
        check(pick(false,"Il pleuvait.","La pluie s'est arrêtée.").isEmpty(),"French rain stops");
        check(pick(false,"窗外下雨了。","雨停了。").isEmpty(),"Chinese rain stops");
        check(pick(false,"비가 내리고 있었다.","비가 그쳤다.").isEmpty(),"Korean rain stops");
        check(pick(false,"La pluie tombait.","Il lut le livre.").equals("rain"),"French dialogue inherits sound");
        check(pick(false,"没有下雨。").isEmpty(),"Chinese negated scene");
        check(pick(false,"Er stellte sich vor, es regnete.").isEmpty(),"German imagined sound");
        for(SoundScenes.Track t:SoundScenes.TRACKS)check(t.source().startsWith("https://commons.wikimedia.org/wiki/File:")&&t.licenseUrl().startsWith("https://"),"credits");
        System.out.println("Sound scene checks passed");
    }
}

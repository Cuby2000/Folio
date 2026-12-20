package app.folio;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

/** Conservative English/Spanish scene detection. Dialogue inherits recent surroundings, not random effects. */
final class SoundScenes {
    static final class Track {
        final String id,name,es,file,credit,license;
        final Pattern cues;
        Track(String id,String name,String es,String file,String credit,String license,String cues){
            this.id=id;this.name=name;this.es=es;this.file=file;this.credit=credit;this.license=license;
            this.cues=Pattern.compile("\\b(?:"+cues+")\\b");
        }
        String source(){return "https://commons.wikimedia.org/wiki/File:"+file;}
        String licenseUrl(){return license.equals("CC BY 3.0")?"https://creativecommons.org/licenses/by/3.0/":license.equals("CC0")?"https://creativecommons.org/publicdomain/zero/1.0/":"https://creativecommons.org/publicdomain/mark/1.0/";}
    }
    static final Track[] TRACKS={
        new Track("rain","Rain","Lluvia","Rain_(1).ogg","ezwa","Public domain","rain(?:ing|fall|drops|y)?|downpour|rainstorm|lluvia|llovia|lloviendo|aguacero|gotas de lluvia|tormenta"),
        new Track("thunder","Rain and thunder","Lluvia y truenos","Rain_and_thunder.ogg","Caesar","Public domain","thunder(?:ed|ing|storm)?|thunderclap|trueno(?:s)?|tronaba|tormenta electrica"),
        new Track("fire","Crackling fire","Chimenea","Campfire_sound_ambience.ogg","Glaneur de sons","CC BY 3.0","campfire|fireplace|crackling fire|burning logs|chimenea|fogata|hoguera|lena ardiendo|fuego crepitaba"),
        new Track("cafe","Café chatter","Murmullo de café","Cafe_ambiance.ogg","Marble Toast","CC0","coffee shop|cafe|restaurant|tavern|pub|cafeteria|restaurante|taberna|bar lleno"),
        new Track("crowd","Distant people talking","Conversaciones lejanas","Group_discussion_1.ogg","ezwa","Public domain","crowd murmured|crowd chatter|crowded room|people chatting|people talking nearby|background conversations|crowd of people|multitud murmuraba|gente conversaba|gente hablando|conversaciones de fondo|sala llena de gente"),
        new Track("birds","Garden birds","Pájaros","Birds_chirping_in_a_garden.ogg","Akum20","CC0","birds chirp(?:ed|ing)?|birds sang|birdsong|birds singing|pajaros cantaban|aves cantaban|canto de aves|trinos"),
        new Track("forest","Forest","Bosque","20090610_0_ambience.ogg","nille","Public domain","forest|woodland|woods|jungle|bosque|selva"),
        new Track("ocean","Ocean waves","Olas del mar","Oceanwavescrushing.ogg","Luftrum","CC BY 3.0","ocean waves|sea shore|seashore|beach|waves crashed|waves lapped|shoreline|playa|orilla del mar|olas del mar|olas rompian|costa"),
        new Track("wind","Wind","Viento","Howling_wind.ogg","Tvabutzku1234","CC0","howling wind|wind howled|gale|wind whistled|gusts of wind|viento aullaba|viento silbaba|vendaval|rafagas de viento"),
        new Track("pond","Night insects and frogs","Grillos y ranas","Nature_sounds_ambience_in_a_Dordogne_pond.ogg","Glaneur de sons","CC BY 3.0","crickets|frogs croak(?:ed|ing)?|pond at dusk|grillos|ranas croaban|estanque al anochecer"),
        new Track("stream","Flowing water","Agua corriente","Flowing-water-100019.ogg","Fg2","Public domain","babbling brook|flowing stream|stream flowed|river flowed|running water|arroyo|rio corria|agua corriente|agua fluia"),
        new Track("city","City street","Calle urbana","Sunday_in_the_city_street_noise2.ogg","cori","Public domain","busy street|city street|street traffic|cars passed|traffic noise|calle concurrida|trafico de la ciudad|coches pasaban|ruido del trafico"),
        new Track("train","Train ambience","Tren","Train_sounds_from_Iowa_-_Glaneur_de_sons.ogg","Glaneur de sons","CC BY 3.0","steam train|train approached|train rumbled|steam locomotive|tren de vapor|locomotora de vapor|tren se acercaba"),
    };
    static final Pattern RESET=Pattern.compile("\\b(?:the rain stopped|stopped raining|fire went out|left the forest|left the cafe|left the restaurant|left the beach|left the crowd|entered a quiet room|back in the quiet room|silence fell|all was silent|dejo de llover|paro la lluvia|se apago el fuego|salieron del bosque|salieron de la cafeteria|salieron del restaurante|salieron de la playa|entro en una habitacion silenciosa|se hizo el silencio)\\b");
    static final Pattern UNREAL=Pattern.compile("\\b(?:no rain|not raining|no longer raining|no thunder|without rain|no birds|imagined|dreamed of|remembered the|hoped for|forecast|would rain|might rain|as if|like thunder|rain of|ocean of|sea of|sin lluvia|no llovia|no estaba lloviendo|no habia lluvia|imagino|sonaba con|recordo la|pronostico|como si|lluvia de ideas|mar de dudas)\\b");
    static String normalized(String s){
        return Normalizer.normalize(s,Normalizer.Form.NFD).replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT);
    }
    static Track choose(List<String> lines,int pos,boolean music){
        if(music||lines==null||pos<0||pos>=lines.size())return null;
        for(int i=pos;i>=Math.max(0,pos-5);i--){
            String s=normalized(lines.get(i));
            if(RESET.matcher(s).find())return null;
            if(UNREAL.matcher(s).find())continue;
            Track best=null;int score=0;
            for(Track t:TRACKS){
                java.util.regex.Matcher m=t.cues.matcher(s);
                while(m.find()){
                    int strength=m.group().length();
                    if(t.id.equals("thunder"))strength+=30;
                    if(strength>score){best=t;score=strength;}
                }
            }
            if(best!=null)return best;
        }
        return null;
    }
    static String credits(){
        StringBuilder s=new StringBuilder();
        for(Track t:TRACKS)s.append(t.name).append(" — ").append(t.credit).append("\n").append(t.license).append(" · ").append(t.licenseUrl()).append("\n").append(t.source()).append("\nTrimmed, level-adjusted, loop-smoothed and converted to MP3 for Folio.\n\n");
        return s.toString();
    }
}

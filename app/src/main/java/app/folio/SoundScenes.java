package app.folio;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

/** Offline, bilingual, conservative scene matching. No text is sent to a server. */
final class SoundScenes {
    static final class Track {
        final String id,name,es,file,credit,license;
        final boolean music;
        final Pattern cues;
        Track(String id,String name,String es,String file,String credit,String license,boolean music,String cues){
            this.id=id;this.name=name;this.es=es;this.file=file;this.credit=credit;this.license=license;this.music=music;
            this.cues=Pattern.compile("\\b(?:"+cues+")\\b");
        }
        String source(){return "https://commons.wikimedia.org/wiki/File:"+file;}
        String licenseUrl(){return license.equals("CC BY 3.0")?"https://creativecommons.org/licenses/by/3.0/":license.equals("CC0")?"https://creativecommons.org/publicdomain/zero/1.0/":"https://creativecommons.org/publicdomain/mark/1.0/";}
    }
    static final Track[] TRACKS={
        new Track("rain","Rain","Lluvia","Rain_(1).ogg","ezwa","Public domain",false,"rain(?:ing|fall|drops|y)?|downpour|rainstorm|lluvia|llovia|lloviendo|aguacero|gotas de lluvia|tormenta"),
        new Track("fire","Crackling fire","Fuego","Campfire_sound_ambience.ogg","Glaneur de sons","CC BY 3.0",false,"campfire|fireplace|crackling fire|burning logs|chimenea|fogata|hoguera|lena ardiendo|fuego crepitaba"),
        new Track("cafe","Café chatter","Murmullo de café","Cafe_ambiance.ogg","Marble Toast","CC0",false,"cafe|coffee shop|restaurant|tavern|pub|crowded room|crowd murmured|cafeteria|restaurante|taberna|bar lleno|multitud murmuraba"),
        new Track("forest","Forest birds","Bosque y aves","20090610_0_ambience.ogg","nille","Public domain",false,"forest|woodland|woods|jungle|birds chirp(?:ed|ing)?|bosque|selva|pajaros cantaban|canto de aves"),
        new Track("ocean","Ocean waves","Olas del mar","Oceanwavescrushing.ogg","Luftrum","CC BY 3.0",false,"ocean|sea|sea shore|seashore|beach|waves crashed|waves lapped|shoreline|oceano|mar|playa|orilla del mar|olas|costa"),
        new Track("wind","Howling wind","Viento","Howling_wind.ogg","Tvabutzku1234","CC0",false,"howling wind|wind howled|gale|wind whistled|viento aullaba|viento silbaba|vendaval|rafagas"),
        new Track("pond","Night pond","Estanque nocturno","Nature_sounds_ambience_in_a_Dordogne_pond.ogg","Glaneur de sons","CC BY 3.0",false,"crickets|frogs croak(?:ed|ing)?|pond at dusk|grillos|ranas croaban|estanque al anochecer"),

        new Track("stream","Flowing water","Agua corriente","Flowing-water-100019.ogg","Fg2","Public domain",false,"babbling brook|flowing stream|stream burbled|running creek|arroyo murmuraba|agua corriente|riachuelo"),
        new Track("train","Train ride","Viaje en tren","Complete_train_ride_4_minutes.ogg","stephan / PDSounds","Public domain",false,"aboard the train|inside the train|train carriage|train rattled|train rumbled|vagon del tren|tren traqueteaba|a bordo del tren"),
        new Track("street","Street sounds","Sonidos de la calle","Sunday_in_the_city_street_noise2.ogg","Cori Samuel / PDSounds","Public domain",false,"street traffic|cars passed|traffic noise|busy city street|city traffic|ruido del trafico|coches pasaban|calle transitada"),
    };
    static String normalized(String s){
        return Normalizer.normalize(s,Normalizer.Form.NFD).replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT);
    }
    private static final Map<String,Pattern> ENDS=new HashMap<>();
    private static final Pattern CHANGE=Pattern.compile("\\b(?:the next morning|the next day|hours later|the following day|meanwhile elsewhere|a la manana siguiente|al dia siguiente|horas despues)\\b");
    static {
        end("rain","rain (?:had )?(?:stopped|ended|ceased)|stopped raining|no rain|no longer raining|dejo de llover|paro la lluvia|ces[oó] la lluvia|no llovia|sin lluvia|rained (?:money|gold)|rain of (?:money|gold)");
        end("fire","fire (?:had )?(?:gone|went) out|fire died|extinguished the fire|put out the fire|se apago el fuego|apagaron la fogata|apagaron el fuego");
        end("forest","left the (?:forest|woods)|out of the woods|salieron del bosque|dejaron el bosque");
        end("cafe","left the (?:cafe|restaurant|tavern|pub)|salieron del (?:cafe|restaurante)|salieron de la (?:cafeteria|taberna)");
        end("ocean","left the beach|away from the sea|salieron de la playa|dejaron la playa");
        end("wind","wind (?:had )?(?:stopped|died down|ceased)|ceso el viento|el viento se calmo");
        end("pond","crickets fell silent|frogs fell silent|dejaron de cantar los grillos");
        end("stream","left the stream|left the brook|dejaron el arroyo");
        end("train","got off the train|left the train|bajaron del tren|salieron del tren");
        end("street","went indoors|entered the house|entraron en la casa");
    }
    private static void end(String id,String regex){ENDS.put(id,Pattern.compile("\\b(?:"+regex+")\\b"));}
    /** Recent evidence, independent stop cues and silence when context is unknown. */
    static Track choose(List<String> lines,int pos,boolean music){
        if(music||lines.isEmpty()||pos<0||pos>=lines.size())return null;
        for(int i=pos;i>=Math.max(0,pos-5);i--){
            String s=normalized(lines.get(i));
            boolean ended=false;
            for(Track t:TRACKS){
                Pattern stop=ENDS.get(t.id);
                if(stop!=null&&stop.matcher(s).find()){ended=true;continue;}
                if(t.cues.matcher(s).find())return t;
            }
            if(ended||CHANGE.matcher(s).find())return null;
        }
        return null;
    }
    static String credits(){
        StringBuilder s=new StringBuilder();
        for(Track t:TRACKS)s.append(t.name).append(" — ").append(t.credit).append("\n").append(t.license).append(" · ").append(t.licenseUrl()).append("\n").append(t.source()).append("\nPlayback loop and volume adjusted; recording file unchanged.\n\n");
        return s.toString();
    }
}

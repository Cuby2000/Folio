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
        new Track("calm","Satie · Gymnopédie No. 1","Satie · Gymnopédie n.º 1","Erik_Satie_-_gymnopedies_-_la_1_ere._lent_et_douloureux.ogg","Robin Alciatore","Public domain",true,"peaceful|serene|quietly|calm|at peace|tranquil[oa]s?|seren[oa]s?|en paz|calma"),
        new Track("reflect","Bach · Goldberg Aria","Bach · Aria Goldberg","Goldberg_Variations_01_Aria.ogg","Kimiko Ishizaka / Open Goldberg Variations","CC0",true,"remembered|memories|nostalgia|reflection|recalled|recordo|recordaba|recuerdos|reflexion|nostalgia"),
        new Track("joy","Bach · Goldberg Variation 1","Bach · Variación Goldberg 1","Goldberg_Variations_02_Variatio_1_a_1_Clav.ogg","Kimiko Ishizaka / Open Goldberg Variations","CC0",true,"celebrat(?:ed|ion|ing)|joyful|happiness|laughed|delighted|alegria|celebracion|celebraron|felicidad|riendo|rio"),
        new Track("sad","Bach · Goldberg Variation 25","Bach · Variación Goldberg 25","Goldberg_Variations_26_Variatio_25_a_2_Clav.ogg","Kimiko Ishizaka / Open Goldberg Variations","CC0",true,"grief|sorrow|wept|heartbroken|mourn(?:ed|ing)|tristeza|dolor profundo|lloro|lloraba|duelo"),
        new Track("tender","Chopin · Nocturne Op. 9 No. 2","Chopin · Nocturno op. 9 n.º 2","Chopin_Nocturne_No._2_in_E_Flat_Major,_Op._9.ogg","Peter Johnston / Musopen","CC0",true,"tenderness|romantic|embraced|kissed|affection|ternura|romantic[oa]|abrazaron|besaron|carino")
    };
    static String normalized(String s){
        return Normalizer.normalize(s,Normalizer.Form.NFD).replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT);
    }
    /** Recent sentences carry more weight; no preview of future events. */
    static Track choose(List<String> lines,int pos,boolean music){
        if(lines.isEmpty()||pos<0||pos>=lines.size())return null;
        Track best=null;int bestScore=0;
        for(Track t:TRACKS){
            if(t.music!=music)continue;
            int score=0;
            for(int i=pos;i>=Math.max(0,pos-5);i--){
                String s=normalized(lines.get(i));
                if(s.matches(".*\\b(no longer|stopped raining|rain stopped|fire went out|left the forest|dejo de llover|paro la lluvia|se apago el fuego|salieron del bosque)\\b.*")&&t.cues.matcher(s).find())break;
                if(t.cues.matcher(s).find())score+=6-(pos-i);
            }
            if(score>bestScore){best=t;bestScore=score;}
        }
        return best;
    }
    static String credits(){
        StringBuilder s=new StringBuilder();
        for(Track t:TRACKS)s.append(t.name).append(" — ").append(t.credit).append("\n").append(t.license).append(" · ").append(t.licenseUrl()).append("\n").append(t.source()).append("\nPlayback loop and volume adjusted; recording file unchanged.\n\n");
        return s.toString();
    }
}

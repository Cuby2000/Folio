package app.folio;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

/** Conservative multilingual scene detection; no sound is chosen without an environmental cue. */
final class SoundScenes {
    static final class Track {
        final String id,name,es,file,credit,license;
        final Pattern cues;
        Track(String id,String name,String es,String file,String credit,String license,String cues){
            this.id=id;this.name=name;this.es=es;this.file=file;this.credit=credit;this.license=license;
            this.cues=scenePattern(cues+"|"+extra(id),eastAsian(id));
        }
        String source(){return "https://commons.wikimedia.org/wiki/File:"+file;}
        String licenseUrl(){return license.equals("CC BY 3.0")?"https://creativecommons.org/licenses/by/3.0/":license.equals("CC0")?"https://creativecommons.org/publicdomain/zero/1.0/":"https://creativecommons.org/publicdomain/mark/1.0/";}
    }
    // Require word boundaries for space-delimited languages, but not for Japanese,
    // Chinese, or Korean text where scene terms can sit next to other letters.
    static Pattern scenePattern(String words,String asian){
        return Pattern.compile("(?<![\\p{L}\\p{M}\\p{N}])(?:"+normalized(words)+")(?![\\p{L}\\p{M}\\p{N}])"+(asian.isEmpty()?"":"|(?:"+normalized(asian)+")"));
    }
    // Explicit environmental phrases in French, German, Italian, Portuguese,
    // Russian, Romanian and Arabic; avoid dialogue or emotions as triggers.
    static String extra(String id){
        switch(id){
            case "rain":return "pluie tombait|il pleuvait|il pleut|gouttes de pluie|regen fiel|es regnete|es regnet|regentropfen|pioveva|piove|cadeva la pioggia|gocce di pioggia|chovia|estava chovendo|chuva caía|gotas de chuva|шёл дождь|идёт дождь|дождь лил|капли дождя|ploua|plouă|picături de ploaie|هطل المطر|كانت تمطر|تساقط المطر|قطرات المطر";
            case "thunder":return "grondement du tonnerre|tonnerre grondait|donner grollte|donnerschlag|tuono rimbombava|tuoni|trovão roncava|trovões|гром гремел|раскат грома|tunetul răsuna|se auzea tunetul|دوى الرعد|صوت الرعد";
            case "fire":return "feu crépitait|cheminée|feu de camp|feuer knisterte|kaminfeuer|lagerfeuer|fuoco crepitava|camino acceso|falò|fogo crepitava|lareira|fogueira|костёр|камин|огонь потрескивал|focul trosnea|șemineu|foc de tabără|مدفأة|نار المخيم|النار تتقد";
            case "cafe":return "café|restaurant|brasserie|kneipe|kaffeehaus|gaststätte|ristorante|caffetteria|taverna|cafeteria|restaurante|taberna|кафе|ресторане|restaurant|cafenea|مقهى|مطعم";
            case "crowd":return "la foule murmurait|gens discutaient|menschen unterhielten sich|menge murmelte|folla mormorava|gente parlava|multidão murmurava|pessoas conversavam|толпа говорила|люди разговаривали|mulțimea murmura|oamenii vorbeau|همهمة الحشد|ناس يتحدثون";
            case "birds":return "oiseaux chantaient|chant des oiseaux|vögel zwitscherten|vogelgezwitscher|uccelli cinguettavano|canto degli uccelli|pássaros cantavam|canto dos pássaros|птицы пели|щебет птиц|păsările cântau|ciripit de păsări|زقزقة العصافير|الطيور تغرد";
            case "forest":return "forêt|dans les bois|wald|wäldern|foresta|bosco|floresta|florestas|в лесу|лесу|лес|pădure|pădurea|غابة|الغابة";
            case "ocean":return "vagues de la mer|vagues s'écrasaient|plage|brandung|meereswellen|strand|onde del mare|spiaggia|ondas do mar|praia|морские волны|волны разбивались|на пляже|valurile mării|plajă|أمواج البحر|الشاطئ";
            case "wind":return "vent hurlait|vent soufflait|rafales de vent|wind heulte|wind pfiff|windböen|vento ululava|vento fischiava|rajadas de vento|vento uivava|ветер выл|порывы ветра|vântul șuiera|rafale de vânt|عواء الرياح|هبت الرياح";
            case "pond":return "grillons chantaient|grenouilles coassaient|grillen zirpten|frösche quakten|grilli cantavano|rane gracidavano|grilos cantavam|sapos coaxavam|сверчки стрекотали|лягушки квакали|greierii cântau|broaștele orăcăiau|صوت الصراصير|نقيق الضفادع";
            case "stream":return "ruisseau coulait|eau courante|bach plätscherte|fließendes wasser|ruscello scorreva|acqua corrente|riacho corria|água corrente|ручей журчал|река текла|pârâul curgea|apa curgea|خرير الماء|جدول الماء";
            case "city":return "rue animée|circulation urbaine|verkehrslärm|belebte straße|traffico cittadino|strada trafficata|rua movimentada|trânsito da cidade|шум машин|оживлённая улица|stradă aglomerată|zgomotul traficului|ضجيج المرور|شارع مزدحم";
            case "train":return "train à vapeur|train grondait|dampflok|zug ratterte|treno a vapore|treno sferragliava|trem a vapor|comboio a vapor|паровоз|поезд грохотал|tren cu aburi|trenul hurduca|قطار بخاري|هدير القطار";
            default:return "(?!)";
        }
    }
    static String eastAsian(String id){
        switch(id){
            case "rain":return "下雨|雨滴|雨声|大雨滂沱|雨が降|雨音|降りしきる雨|비가 내리|빗소리|빗방울";
            case "thunder":return "雷声|雷鸣|打雷|雷が鳴|雷鳴|천둥소리|천둥이 울";
            case "fire":return "壁炉|篝火|火炉|暖炉|焚き火|薪がはぜ|벽난로|모닥불|장작이 타";
            case "cafe":return "咖啡馆|咖啡厅|餐厅|喫茶店|カフェ|レストラン|카페|식당";
            case "crowd":return "人群低语|人群嘈杂|人们交谈|人々のざわめき|人々が話し|사람들이 이야기를|군중이 웅성";
            case "birds":return "鸟儿鸣叫|鸟鸣|鸟儿歌唱|鳥がさえず|鳥のさえずり|새들이 지저귀|새소리";
            case "forest":return "森林|树林|林中|森の中|森林|숲속|숲을 지나";
            case "ocean":return "海浪|浪花拍打|海滩|波の音|波が打ち|砂浜|파도 소리|파도가 밀려|해변";
            case "wind":return "风在呼啸|狂风呼啸|阵阵大风|風がうな|風が吹き荒|바람이 휘몰아|바람 소리";
            case "pond":return "蟋蟀鸣叫|蛙鸣|青蛙呱呱|コオロギが鳴|カエルの鳴き声|귀뚜라미 소리|개구리 울음";
            case "stream":return "溪水流淌|潺潺流水|流水声|小川が流|せせらぎ|시냇물 소리|시냇물이 흐";
            case "city":return "繁忙的街道|车流声|交通噪音|車の往来|交通の騒音|번화한 거리|교통 소음";
            case "train":return "蒸汽火车|火车轰鸣|列车驶过|蒸気機関車|列車が走|증기기관차|기차가 달";
            default:return "";
        }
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
    static final Pattern RESET=scenePattern("the rain stopped|stopped raining|fire went out|left the forest|left the cafe|left the restaurant|left the beach|left the crowd|entered a quiet room|back in the quiet room|silence fell|all was silent|dejo de llover|paro la lluvia|se apago el fuego|salieron del bosque|salieron de la cafeteria|salieron del restaurante|salieron de la playa|entro en una habitacion silenciosa|se hizo el silencio|la pluie s'est arrêtée|il ne pleuvait plus|le feu s'est éteint|ils quittèrent la forêt|le silence tomba|der regen hörte auf|es regnete nicht mehr|das feuer erlosch|verließen den wald|stille kehrte ein|smise di piovere|il fuoco si spense|lasciarono il bosco|cadde il silenzio|a chuva parou|parou de chover|o fogo se apagou|saíram da floresta|caiu o silêncio|дождь прекратился|дождь перестал|огонь погас|вышли из леса|наступила тишина|ploaia s-a oprit|s-a oprit ploaia|a încetat să plouă|focul s-a stins|au ieșit din pădure|s-a făcut liniște|توقف المطر|انطفأت النار|ساد الصمت|غادروا الغابة","雨停了|雨止了|火熄灭了|恢复了安静|雨がやんだ|雨が止んだ|火が消え|静かになっ|비가 그쳤|불이 꺼졌|조용해졌");
    static final Pattern UNREAL=scenePattern("no rain|not raining|no longer raining|no thunder|without rain|no birds|imagined|dreamed of|remembered the|hoped for|forecast|would rain|might rain|as if|like thunder|rain of|ocean of|sea of|sin lluvia|no llovia|no estaba lloviendo|no habia lluvia|imagino|sonaba con|recordo la|pronostico|como si|lluvia de ideas|mar de dudas|pas de pluie|sans pluie|imaginait|rêvait de|kein regen|ohne regen|stellte sich vor|träumte von|non pioveva|senza pioggia|immaginava|sognava|sem chuva|não chovia|imaginava|sonhava com|нет дождя|без дождя|представлял|мечтал|nu ploua|fără ploaie|își imagina|visa la|لا مطر|لم تمطر|بدون مطر|تخيل|حلم ب","没有下雨|没有雨|想象|梦见|雨は降っていない|雨が降らない|想像した|夢を見た|비가 안 내리|비가 오지 않|상상했|꿈을 꾸");
    static String normalized(String s){
        return Normalizer.normalize(Normalizer.normalize(s,Normalizer.Form.NFD).replaceAll("\\p{M}+",""),Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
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

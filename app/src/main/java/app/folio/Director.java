package app.folio;

import java.util.*;
import java.util.regex.*;

/** A local, rule-based Spanish scene planner. Only the book words enter the text channel. */
final class Director {
    static final String[] LABELS={"Automática","Calma","Alegría","Tristeza","Enfado","Miedo","Sorpresa","Sarcasmo","Ternura","Susurro","Duda","Suspense"};
    private static final String[] STYLE={"","relaxed and conversational, with fluid connected phrasing",
        "delighted and excited, smiling brightly with lively rising intonation",
        "deeply sad and disappointed, a heavy breath and falling, fragile endings",
        "angry and frustrated, tense jaw, firm attacks and sharp stresses",
        "frightened and nervous, trembling breath and urgent uneven phrasing",
        "surprised and confused, catch your breath then question in disbelief",
        "dry sarcastic humor, a wry smile and ironic stress",
        "affectionate and tender, warm legato phrasing",
        "whisper intimately, breathy and secretive with clear consonants",
        "hesitant, uncertain, briefly falter before committing",
        "suspenseful, holding your breath and delaying the revelation"};
    private static final String[] CUES={"","","alegría|feliz|sonrió|ganamos|conseguimos|por fin|emocionad[ao]|celebró",
        "triste\\p{L}*|decepción|llor\\p{L}*|perdimos|murió|suspiró|echo de menos|despedida|sollozó|dolor",
        "furios[ao]|ira|basta|odio|maldita|gritó|rabia|enfadad[ao]|injusto",
        "miedo|tembl\\p{L}*|terror|asustad[ao]|nervios[ao]|peligro|aterrad[ao]|socorro",
        "sorpresa|increíble|cómo que|no entiendo|sorprendid[ao]|de verdad",
        "ironía|sarcasmo|sí, claro|muy gracioso|bromeó|se rio|rió",
        "cariño|te quiero|ternura|mi amor|abrazó|dulzura",
        "susurró|en voz baja|silencio|murmuró","quizás|tal vez|no sé|dudó|vaciló",
        "pasos|oscuridad|de pronto|crujido|sombra|tormenta"};
    private static final Pattern[] patterns=new Pattern[CUES.length];
    static {
        for(int i=2;i<CUES.length;i++)patterns[i]=Pattern.compile("(?<![\\p{L}])(?:"+CUES[i]+")(?![\\p{L}])");
    }
    private static final String[] VOICES={"serena","vivian","sohee","ono_anna","vivian","eric","ryan","aiden","uncle_fu","dylan"};
    static String speaker(int id){return id==230?"vivian":VOICES[id-210];}
    static final int[] selectable={210,211,212,213,215,216,217,218,219};
    static final String[] LANGUAGES={"en","es","de","fr","it","pt","ru","zh","ja","ko"};
    static String code(String language){return language==null?"":Locale.forLanguageTag(language.replace('_','-')).getLanguage();}
    static boolean supports(String language){return Arrays.asList(LANGUAGES).contains(code(language));}
    static String languageName(String language){return Locale.forLanguageTag(code(language)).getDisplayLanguage(Locale.ENGLISH);}
    static String languageList(){List<String> names=new ArrayList<>();for(String lang:LANGUAGES)names.add(languageName(lang));return String.join(" · ",names);}
    static int narrator(String language){
        switch(code(language)){case "es":return 210;case "zh":return 211;case "ja":return 213;case "ko":return 212;default:return 216;}
    }
    static List<List<Cast.Part>> multilingualCast(List<String> lines,String language,boolean single){
        String lang=code(language);
        if(!supports(lang))throw new IllegalArgumentException("Unsupported Ultra Natural language");
        if(single){
            List<List<Cast.Part>> result=new ArrayList<>();
            for(String line:lines){Cast.Part p=new Cast.Part(line,"Narrator",narrator(lang),1f,1f);p.language=lang;result.add(Collections.singletonList(p));}
            return result;
        }
        List<List<Cast.Part>> result=Cast.plan(lines,lang,false);
        for(int i=0;i<result.size();i++){
            List<Cast.Part> parts=new ArrayList<>();
            for(Cast.Part p:result.get(i)){
                int voice=p.voice>=200&&p.voice<210?p.voice+10:p.voice;
                if(!"es".equals(lang)&&"Narrator".equals(p.character))voice=narrator(lang);
                Cast.Part out=withVoice(p,voice);out.language=lang;parts.add(out);
            }
            result.set(i,parts);
        }
        return result;
    }
    static String sample(String language){
        switch(code(language)){
            case "es":return Cast.ES_TEXT;
            case "en":return Cast.EN_TEXT;
            case "de":return "Der Regen fiel leise auf das Dach. Was für ein schöner Abend!";
            case "fr":return "La pluie tombait doucement sur le toit. Quelle belle soirée !";
            case "it":return "La pioggia cadeva dolcemente sul tetto. Che bella serata!";
            case "pt":return "A chuva caía suavemente no telhado. Que noite bonita!";
            case "ru":return "Дождь тихо стучал по крыше. Какой прекрасный вечер!";
            case "zh":return "雨轻轻地落在屋顶上。多么美好的夜晚！";
            case "ja":return "雨が静かに屋根を打っていた。なんて素敵な夜でしょう。";
            case "ko":return "비가 지붕 위에 조용히 내리고 있었다. 정말 아름다운 밤이야!";
            default:return Cast.EN_TEXT;
        }
    }
    static String displayVoice(int id){String name=speaker(id);return name.substring(0,1).toUpperCase(Locale.ROOT)+name.substring(1).replace('_',' ');}
    static Cast.Part withVoice(Cast.Part part,int voice){Cast.Part copy=new Cast.Part(part.text,part.character,voice,part.pace,part.pitch,part.context);copy.direction=part.direction;copy.language=part.language;return copy;}
    static void applyVoices(List<List<Cast.Part>> plan,Map<String,Integer> choices){for(int i=0;i<plan.size();i++){List<Cast.Part> row=plan.get(i);ArrayList<Cast.Part> updated=new ArrayList<>(row.size());for(Cast.Part part:row){Integer voice=choices.get(part.character);updated.add(voice==null?part:withVoice(part,voice));}plan.set(i,updated);}}
    static List<List<Cast.Part>> singleNarrator(List<String> lines){
        List<List<Cast.Part>> result=new ArrayList<>();
        for(String line:lines)result.add(Collections.singletonList(new Cast.Part(line,"Narrator",Cast.narrator("es"),1f,1f)));
        return result;
    }
    static int seed(String text){return text.hashCode() & 0x7fffffff;}
    static String instruction(int first,int second,int strength,String personality,String emphasis){
        if(strength==0)first=1;
        String intensity=first==1?"":strength<35?"Slightly ":strength<70?"Clearly ":"Intensely ";
        return "Speak natural Spanish. "+intensity+STYLE[first]+". "+
            (first!=1&&second>1&&second!=first?"Blend in a hint of "+STYLE[second]+". ":"")+
            personality+(emphasis.isEmpty()?"":" Stress "+emphasis+".")+" Breathe at phrase boundaries.";
    }
    private static final Pattern FOCUS=Pattern.compile("(?<![\\p{L}])(?:[A-ZÁÉÍÓÚÑ]{3,}|nunca|jamás|ahora|siempre|solo|nadie|aquí)(?![\\p{L}])");
    static void plan(List<List<Cast.Part>> lines,int manual,int strength){
        Map<String,float[]> memory=new HashMap<>();
        Map<String,int[]> habits=new HashMap<>();
        String previous="";
        for(int row=0;row<lines.size();row++){
            List<Cast.Part> parts=lines.get(row);
            for(int j=0;j<parts.size();j++){
                Cast.Part part=parts.get(j);
                String local=(part.text+" "+part.context.split("\u001f",-1)[0]).toLowerCase(Locale.ROOT);
                String next=j+1<parts.size()?parts.get(j+1).text:row+1<lines.size()&&!lines.get(row+1).isEmpty()?lines.get(row+1).get(0).text:"";
                float[] weights=memory.computeIfAbsent(part.character,k->new float[CUES.length]);
                int[] traits=habits.computeIfAbsent(part.character,k->new int[2]);
                if(local.contains("susurró")||local.contains("murmuró"))traits[0]++;
                if(local.contains("gritó")||part.text.contains("!"))traits[1]++;
                String personality=traits[0]>traits[1]+1?"Reserved, understated. ":traits[1]>traits[0]+1?"Outgoing, direct. ":"";
                int first=1,second=0;
                weights[1]=.29f;
                String future=next.toLowerCase(Locale.ROOT);
                for(int i=2;i<weights.length;i++){
                    Matcher trigger=patterns[i].matcher(local);
                    boolean explicit=trigger.find();
                    float cue=explicit?1f:patterns[i].matcher(previous).find()?.39f:patterns[i].matcher(future).find()?.17f:0;
                    if(i==10&&(local.contains("…")||local.contains("...")))cue=Math.max(cue,.65f);
                    weights[i]=Math.min(1.4f,weights[i]*.42f+cue);
                    if(weights[i]>weights[first]){second=first;first=i;}
                    else if(weights[i]>weights[second])second=i;
                }
                Matcher focus=FOCUS.matcher(part.text);
                int level=manual>0?strength:Math.min(100,Math.round(strength*weights[first]*(part.text.contains("!")?1.25f:1)));
                part.direction=instruction(manual>0?manual:first,manual>0||weights[second]<.3f?0:second,level,personality,focus.find()?focus.group():"");
                if(!"es".equals(part.language)){
                    if(manual==0)part.direction="Speak natural "+languageName(part.language)+". Use the meaning of the text to choose appropriate emotion, conversational rhythm, clear pronunciation and natural pauses.";
                    else part.direction=part.direction.replace("Speak natural Spanish.","Speak natural "+languageName(part.language)+".");
                }
                previous=part.text.toLowerCase(Locale.ROOT);
            }
        }
    }
}

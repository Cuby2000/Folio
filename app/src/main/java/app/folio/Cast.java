package app.folio;

import java.util.*;
import java.util.regex.*;

/** Local, deterministic dialogue attribution. No book text leaves the device. */
final class Cast {
    static final String EN="cast-demo-en.txt", ES="cast-demo-es.txt";
    static final String EN_TEXT="At the lighthouse, a young woman named Mara met a boy named Leo and an elderly man named Esteban.\n\nMara said, “The storm is coming. We should hurry!”\n\nLeo shouted, “Look! There is a light on the boat!”\n\nEsteban whispered, “Stay calm, my friends. I have seen this before.”\n\nMara asked, “Can we help them?”\n\nLeo said, “I can ring the bell!”\n\nEsteban said, “Good idea. Let us guide them home.”\n\nLeo laughed, “Ha, ha! I almost dropped the bell!”\n\nEsteban sighed, “I still miss my father.”\n\nMara whispered, “He would be proud of you.”\n\nLeo exclaimed, “They made it!”\n\nTogether, they watched the boat reach the shore.";
    static final String ES_TEXT="En el faro, una joven llamada Mara conoció a un niño llamado Leo y a un anciano llamado Esteban.\n\nMara dijo: «Se acerca la tormenta. ¡Tenemos que darnos prisa!»\n\nLeo gritó: «¡Miren! ¡Hay una luz en el barco!»\n\nEsteban susurró: «Tranquilos, amigos. Ya he visto esto antes.»\n\nMara preguntó: «¿Podemos ayudarlos?»\n\nLeo dijo: «¡Yo puedo tocar la campana!»\n\nEsteban dijo: «Buena idea. Vamos a guiarlos a casa.»\n\nLeo se rio: «¡Ja, ja! ¡Casi se me cae la campana!»\n\nEsteban suspiró: «Todavía echo de menos a mi padre.»\n\nMara susurró: «Estaría orgulloso de ti.»\n\nLeo exclamó: «¡Lo conseguimos!»\n\nJuntos vieron cómo el barco llegaba a la orilla.";
    // The first field describes only this turn. Adjacent lines supply evidence,
    // never spoken input. Keep memory bounded even in long books.
    static String scene(List<String> lines,int i,String cue,String who){
        StringBuilder c=new StringBuilder(cue).append('\u001f').append(who);
        for(int j=i-1;j>=i-3;j--)c.append('\u001f').append(j<0?"":lines.get(j));
        return c.append('\u001f').append(i+1<lines.size()?lines.get(i+1):"").append('\u001f').append(i).toString();
    }
    static boolean demo(String id){return EN.equals(id)||ES.equals(id);}
    static int[] packs(String lang){return packs(lang,false);}
    static int[] packs(String lang,boolean pocketDemo){return pocketDemo&&"es".equals(lang)?new int[]{narrator(lang),230}:new int[]{narrator(lang)};}
    static int narrator(String lang){return "es".equals(lang)?210:200;}
    static boolean hasDialogue(String text){
        String sample=text.substring(0,Math.min(text.length(),250000));
        Matcher speech=Pattern.compile("(?im)(?:^\\s*[—–]\\s*\\p{L}|"+VERB+"\\s*[,;:]?\\s*[“\\\"«]|[”\\\"»]\\s*[,;:]?\\s*(?:"+VERB+"|"+NAME+"\\s+"+VERB+"))").matcher(sample);
        int turns=0;while(speech.find())if(++turns>=2)return true;
        Matcher quotes=QUOTE.matcher(sample);int substantial=0;
        while(quotes.find())if(quotes.group(1).trim().split("\\s+").length>=3&&++substantial>=3)return true;
        return false;
    }
    static final class Part {
        final String text,character,context;
        String direction;
        String language="es";
        final int voice;
        final float pace,pitch;
        Part(String text,String character,int voice,float pace,float pitch){
            this(text,character,voice,pace,pitch,"");
        }
        Part(String text,String character,int voice,float pace,float pitch,String context){
            this.text=text;this.character=character;this.voice=voice;this.pace=pace;this.pitch=pitch;this.context=context;
        }
    }
    private static final String NAME="([\\p{Lu}][\\p{L}'’\\-]{1,35})";
    private static final String VERB="(?i:said|asked|replied|answered|whispered|shouted|cried|murmured|exclaimed|yelled|laughed|sighed|sobbed|se rio|se rió|suspiró|sollozó|dijo|preguntó|respondió|contestó|susurró|gritó|exclamó|murmuró)";
    private static final String DESC="(?i:young woman|young man|little girl|little boy|elderly woman|elderly man|old woman|old man|woman|man|girl|boy|child|teenager|joven llamada|joven llamado|joven|niña|niño|anciana|anciano|mujer|hombre|adolescente)";
    private static final Pattern PROFILE=Pattern.compile("("+DESC+")\\s+(?:(?i:named|called|llamada|llamado)\\s+)?"+NAME);
    private static final Pattern BEFORE=Pattern.compile(NAME+"\\s+"+VERB+"\\s*[,;:]?\\s*$");
    private static final Pattern AFTER=Pattern.compile("^\\s*[,;:—-]?\\s*(?:"+VERB+"\\s+"+NAME+"|"+NAME+"\\s+"+VERB+")");
    private static final Pattern QUOTE=Pattern.compile("[“\"«]([^”\"»]+)[”\"»]");
    private static final Pattern DASH=Pattern.compile("^\\s*[—–]\\s*(.+?)(?:\\s*—\\s*("+VERB+"\\s+\\p{Lu}[\\p{L}'’\\-]+|\\p{Lu}[\\p{L}'’\\-]+\\s+"+VERB+").*)?$");
    private static final class Person {
        final String name;
        String desc="";
        Person(String n){name=n;}
    }
    private static Person person(Map<String,Person> people,String name){
        return people.computeIfAbsent(name,Person::new);
    }
    private static String attribution(String before,String after){
        Matcher a=BEFORE.matcher(before);
        if(a.find())return a.group(1);
        a=AFTER.matcher(after);
        if(a.find())return a.group(1)!=null?a.group(1):a.group(2);
        return null;
    }
    private static void add(List<Part> out,String text,Person p,String context,String lang){
        text=text.trim();
        if(text.isEmpty())return;
        if(p==null){out.add(new Part(text,"Narrator",narrator(lang),1,1));return;}
        String d=p.desc.toLowerCase(Locale.ROOT), mood=context.toLowerCase(Locale.ROOT);
        boolean female=d.contains("woman")||d.contains("girl")||d.contains("mujer")||d.contains("niña")||d.contains("anciana")||d.equals("joven llamada");
        boolean male=d.contains("man")&&!d.contains("woman")||d.contains("boy")||d.contains("niño")||d.contains("anciano")||d.contains("hombre")||d.equals("joven llamado");
        boolean young=d.contains("young")||d.contains("little")||d.contains("boy")||d.contains("girl")||d.contains("child")||d.contains("niñ")||d.contains("joven")||d.contains("teen")||d.contains("adolescente");
        boolean old=d.contains("elderly")||d.contains("old")||d.contains("ancian");
        int hash=Math.floorMod(p.name.hashCode(),4);
        int voice;
        int base="es".equals(lang)?210:200;
        voice=base+(female?(young?1:3):male?(old?8:young?6:5):new int[]{2,7,4,9}[hash]);
        float pitch=1f, pace=young?1.03f:old?.95f:1f;
        if(!"es".equals(lang)&&mood.matches("(?s).*(whispered|murmured|susurró|murmuró|softly|gently|suavemente).*"))pace*=.96f;
        else if(!"es".equals(lang)&&(mood.matches("(?s).*(shouted|yelled|exclaimed|gritó|exclamó|excited|emocionad).*")||text.contains("!")))pace*=1.04f;
        out.add(new Part(text,p.name,voice,pace,pitch,context));
    }
    static List<List<Part>> plan(List<String> lines,String lang){return plan(lines,lang,false);}
    static List<List<Part>> plan(List<String> lines,String lang,boolean pocketDemo){
        Map<String,Person> people=new LinkedHashMap<>();
        // Collect explicit descriptions once, even when they appear after the first line.
        for(String line:lines){
            Matcher m=PROFILE.matcher(line);
            while(m.find())person(people,m.group(2)).desc=m.group(1);
        }
        List<List<Part>> result=new ArrayList<>();
        Person previous=null, open=null;
        boolean quoteOpen=false;
        String openCue="";
        for(String line:lines){
            List<Part> out=new ArrayList<>();
            String text=line.trim();
            if(quoteOpen){
                int end=closeAt(text,0);
                if(end<0){add(out,text,open,openCue,lang);result.add(out);continue;}
                add(out,text.substring(0,end),open,openCue,lang);
                text=text.substring(end+1);quoteOpen=false;open=null;
            }
            Matcher q=QUOTE.matcher(text);
            int start=0;
            while(q.find()){
                String before=text.substring(start,q.start());
                String after=text.substring(q.end());
                String name=attribution(before,after);
                Person who=name==null?null:person(people,name);
                if(who==null&&previous!=null&&people.size()==2&&before.trim().isEmpty()&&after.trim().isEmpty())
                    for(Person candidate:people.values())if(candidate!=previous){who=candidate;break;}
                if(who==null)who=person(people,"Unknown");
                add(out,before,null,before,lang);
                add(out,q.group(1),who,before+" "+after.split("[«“]",2)[0],lang);
                previous=who;start=q.end();
            }
            String tail=text.substring(start);
            int opening=openAt(tail);
            if(opening>=0){
                String before=tail.substring(0,opening);
                String name=attribution(before,"");
                openCue=before;
                open=person(people,name==null?"Unknown":name);previous=open;
                add(out,before,null,before,lang);
                add(out,tail.substring(opening+1),open,before,lang);
                quoteOpen=true;
            }else if(start==0){
                Matcher dash=DASH.matcher(tail);
                if(dash.matches()){
                    String tag=dash.group(2), name=tag==null?null:attribution("",tag);
                    if(tag!=null)tag=tail.substring(dash.start(2));
                    Person who=person(people,name==null?"Unknown":name);
                    add(out,dash.group(1),who,tail,lang);
                    if(tag!=null)add(out,tag,null,tag,lang);
                    previous=who;
                }else add(out,tail,null,tail,lang);
            }else add(out,tail,null,tail,lang);
            if(out.isEmpty())add(out,line,null,line,lang);
            result.add(out);
        }
        // Only the Spanish comparison demo uses Lola for Mara. Other
        // characters retain their distinct voices, and books are unchanged.
        if(pocketDemo&&"es".equals(lang))for(List<Part> parts:result)
            for(int i=0;i<parts.size();i++){
                Part part=parts.get(i);
                if("Mara".equals(part.character))parts.set(i,new Part(part.text,part.character,230,1f,1f,part.context));
            }
        for(int i=0;i<result.size();i++){
            List<Part> row=result.get(i);
            for(int j=0;j<row.size();j++){
                Part p=row.get(j);
                row.set(j,new Part(p.text,p.character,p.voice,p.pace,p.pitch,scene(lines,i,p.context,p.character)));
            }
        }
        return result;
    }
    private static int openAt(String s){for(int i=0;i<s.length();i++)if("“\"«".indexOf(s.charAt(i))>=0)return i;return -1;}
    private static int closeAt(String s,int from){for(int i=from;i<s.length();i++)if("”\"»".indexOf(s.charAt(i))>=0)return i;return -1;}
}

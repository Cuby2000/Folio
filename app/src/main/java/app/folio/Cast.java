package app.folio;

import java.util.*;
import java.util.regex.*;

/** Local, deterministic dialogue attribution. No book text leaves the device. */
final class Cast {
    static final String EN="cast-demo-en.txt", ES="cast-demo-es.txt";
    static final String EN_TEXT="At the lighthouse, a young woman named Mara met a boy named Leo and an elderly man named Esteban.\n\nMara said, “The storm is coming. We should hurry!”\n\nLeo shouted, “Look! There is a light on the boat!”\n\nEsteban whispered, “Stay calm, my friends. I have seen this before.”\n\nMara asked, “Can we help them?”\n\nLeo said, “I can ring the bell!”\n\nEsteban said, “Good idea. Let us guide them home.”\n\nTogether, they watched the boat reach the shore.";
    static final String ES_TEXT="En el faro, una joven llamada Mara conoció a un niño llamado Leo y a un anciano llamado Esteban.\n\nMara dijo: «Se acerca la tormenta. ¡Tenemos que darnos prisa!»\n\nLeo gritó: «¡Miren! ¡Hay una luz en el barco!»\n\nEsteban susurró: «Tranquilos, amigos. Ya he visto esto antes.»\n\nMara preguntó: «¿Podemos ayudarlos?»\n\nLeo dijo: «¡Yo puedo tocar la campana!»\n\nEsteban dijo: «Buena idea. Vamos a guiarlos a casa.»\n\nJuntos vieron cómo el barco llegaba a la orilla.";
    static final class Part {
        final String text,character,context;
        final int voice,variation;
        final float pace,pitch,tone;
        Part(String text,String character,int voice,int variation,float pace,float pitch,float tone,String context){
            this.text=text;this.character=character;this.voice=voice;this.variation=variation;
            this.pace=pace;this.pitch=pitch;this.tone=tone;this.context=context;
        }
        // Gentle low/high shelving and a small phrase contour after resampling.
        void shape(short[] pcm,int rate){
            if(variation==0)return;
            double low=0,alpha=1-Math.exp(-2*Math.PI*600/rate);
            for(int i=0;i<pcm.length;i++){
                low+=alpha*(pcm[i]-low);
                double contour=Math.sin(Math.PI*i/pcm.length);
                double value=(pcm[i]+tone*(pcm[i]-2*low))*(.96+tone*contour*.35);
                pcm[i]=(short)Math.max(-32768,Math.min(32767,Math.round(value)));
            }
        }
    }
    private static final String NAME="([\\p{Lu}][\\p{L}'’\\-]{1,35})";
    private static final String VERB="(?i:said|asked|replied|answered|whispered|shouted|cried|murmured|exclaimed|yelled|dijo|preguntó|respondió|contestó|susurró|gritó|exclamó|murmuró)";
    private static final String DESC="(?i:young woman|young man|little girl|little boy|elderly woman|elderly man|old woman|old man|woman|man|girl|boy|child|teenager|joven llamada|joven llamado|joven|niña|niño|anciana|anciano|mujer|hombre|adolescente)";
    private static final Pattern PROFILE=Pattern.compile("("+DESC+")\\s+(?:(?i:named|called|llamada|llamado)\\s+)?"+NAME);
    private static final Pattern BEFORE=Pattern.compile(NAME+"\\s+"+VERB+"\\s*[,;:]?\\s*$");
    private static final Pattern AFTER=Pattern.compile("^\\s*[,;:—-]?\\s*(?:"+VERB+"\\s+"+NAME+"|"+NAME+"\\s+"+VERB+")");
    private static final Pattern QUOTE=Pattern.compile("[“\"«]([^”\"»]+)[”\"»]");
    private static final Pattern DASH=Pattern.compile("^\\s*[—–]\\s*(.+?)(?:\\s*—\\s*("+VERB+"\\s+\\p{Lu}[\\p{L}'’\\-]+|\\p{Lu}[\\p{L}'’\\-]+\\s+"+VERB+").*)?$");
    private static final class Person {
        final String name;
        String desc="";
        int count,voice,variation;
        float pace=1,pitch=1,tone;
        Person(String n){name=n;}
    }
    private static Person person(Map<String,Person> people,String name){
        return people.computeIfAbsent(name,Person::new);
    }
    private static String reliable(String name){
        return name.matches("(?iu:He|She|They|We|You|It|Él|Ella|Ellos|Ellas|Yo|Narrator)")?null:name;
    }
    private static String attribution(String before,String after){
        Matcher a=BEFORE.matcher(before);
        if(a.find())return reliable(a.group(1));
        a=AFTER.matcher(after);
        if(a.find())return reliable(a.group(1)!=null?a.group(1):a.group(2));
        return null;
    }
    private static void add(List<Part> out,String text,Person p,String context){
        text=text.trim();
        if(text.isEmpty())return;
        if(p!=null)p.count++;
        out.add(new Part(text,p==null?"Narrator":p.name,0,0,1,1,0,context));
    }
    private static void assign(Person p,List<Integer> free,int variation){
        String d=p.desc.toLowerCase(Locale.ROOT);
        boolean female=d.contains("woman")||d.contains("girl")||d.contains("mujer")||d.contains("niña")||d.contains("anciana")||d.equals("joven llamada");
        boolean male=d.contains("man")&&!d.contains("woman")||d.contains("boy")||d.contains("niño")||d.contains("anciano")||d.contains("hombre")||d.equals("joven llamado");
        boolean young=d.contains("young")||d.contains("little")||d.contains("boy")||d.contains("girl")||d.contains("child")||d.contains("niñ")||d.contains("joven")||d.contains("teen")||d.contains("adolescente");
        boolean old=d.contains("elderly")||d.contains("old")||d.contains("ancian");
        int choice=free.get(0);
        for(int id:free){
            if(id>=200&&id<220&&(female&&id%10<5||male&&id%10>=5)){choice=id;break;}
        }
        p.voice=choice;free.remove(Integer.valueOf(choice));
        p.variation=variation;
        p.pace=young?1.025f:old?.97f:1;
        if(variation>0){
            float direction=variation%2==0?1:-1;
            p.pitch+=direction*(.025f+.007f*(variation%5));
            p.pace+=direction*(.015f+.006f*(variation%4));
            p.tone=direction*(.065f+.009f*(variation%7));
        }
    }
    static List<List<Part>> plan(List<String> lines,String lang,List<Integer> pool){
        Map<String,Person> people=new LinkedHashMap<>();
        // Collect explicit descriptions once, even when they appear after the first line.
        for(String line:lines){
            Matcher m=PROFILE.matcher(line);
            while(m.find())person(people,m.group(2)).desc=m.group(1);
        }
        List<List<Part>> result=new ArrayList<>();
        Person open=null;
        boolean quoteOpen=false;
        for(String line:lines){
            List<Part> out=new ArrayList<>();
            String text=line.trim();
            if(quoteOpen){
                int end=closeAt(text,0);
                if(end<0){add(out,text,open,text);result.add(out);continue;}
                add(out,text.substring(0,end),open,text);
                text=text.substring(end+1);quoteOpen=false;open=null;
            }
            Matcher q=QUOTE.matcher(text);
            int start=0;
            while(q.find()){
                String before=text.substring(start,q.start());
                String after=text.substring(q.end());
                String name=attribution(before,after);
                Person who=name==null?null:person(people,name);
                add(out,before,null,before);
                add(out,q.group(1),who,before+" "+after+" "+q.group(1));
                start=q.end();
            }
            String tail=text.substring(start);
            int opening=openAt(tail);
            if(opening>=0){
                String before=tail.substring(0,opening);
                String name=attribution(before,"");
                open=name==null?null:person(people,name);
                add(out,before,null,before);
                add(out,tail.substring(opening+1),open,tail);
                quoteOpen=true;
            }else if(start==0){
                Matcher dash=DASH.matcher(tail);
                if(dash.matches()){
                    String tag=dash.group(2), name=tag==null?null:attribution("",tag);
                    if(tag!=null)tag=tail.substring(dash.start(2));
                    Person who=name==null?null:person(people,name);
                    add(out,dash.group(1),who,tail);
                    if(tag!=null)add(out,tag,null,tag);
                }else add(out,tail,null,tail);
            }else add(out,tail,null,tail);
            if(out.isEmpty())add(out,line,null,line);
            result.add(out);
        }
        List<Person> ranked=new ArrayList<>(people.values());
        ranked.sort(Comparator.comparingInt((Person p)->p.count).reversed());
        List<Integer> free=new ArrayList<>();
        int allocated=0;
        for(Person p:ranked){
            if(p.count==0)continue;
            if(free.isEmpty())free.addAll(pool.subList(pool.size()==1?0:1,pool.size()));
            int variation=Math.max(0,++allocated-(pool.size()-1));
            assign(p,free,variation);
        }
        for(List<Part> parts:result)for(int i=0;i<parts.size();i++){
            Part part=parts.get(i);
            Person p=people.get(part.character);
            if(p==null||part.character.equals("Narrator")){
                parts.set(i,new Part(part.text,"Narrator",pool.get(0),0,1,1,0,""));continue;
            }
            String mood=part.context.toLowerCase(Locale.ROOT);
            float pace=p.pace;
            if(!lang.equals("es")){
                if(mood.contains("whispered")||mood.contains("murmured"))pace*=.96f;
                else if(mood.contains("shouted")||part.text.contains("!"))pace*=1.04f;
            }
            parts.set(i,new Part(part.text,p.name,p.voice,p.variation,pace,p.pitch,p.tone,part.context));
        }
        return result;
    }
    static String signature(List<List<Part>> plan,String lang,int narrator){
        List<String> values=new ArrayList<>();
        for(List<Part> parts:plan)for(Part p:parts)
            values.add(p.character+"/"+p.voice+"/"+p.variation+"/"+p.pitch+"/"+p.pace+"/"+p.tone);
        return "Cast v7 "+lang+" "+Recording.key(lang,""+narrator,1,values).substring(6);
    }
    private static int openAt(String s){for(int i=0;i<s.length();i++)if("“\"«".indexOf(s.charAt(i))>=0)return i;return -1;}
    private static int closeAt(String s,int from){for(int i=from;i<s.length();i++)if("”\"»".indexOf(s.charAt(i))>=0)return i;return -1;}
}

package app.folio;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

/** Index over existing sentence positions; never changes bookmarks or recordings. */
final class Chapters {
    static final class Entry {
        final int position; final String title;
        Entry(int position,String title){this.position=position;this.title=title;}
    }
    private static final Pattern EXPLICIT=Pattern.compile("(?iu)^(?:chapter|cap[ií]tulo|chapitre|capitol(?:ul)?|kapitel|part(?:e|ie)?|book|libro)\\s+(?:\\d{1,3}|[ivxlcdm]{1,10}|one|two|three|four|five|six|seven|eight|nine|ten|uno|dos|tres|cuatro|cinco)\\b.*");
    private static final Pattern NUMBER=Pattern.compile("^\\s*(\\d{1,3})[.)]?\\s+(\\p{Lu}[^\\n]{3,150})$");
    private static final Pattern FRONT=Pattern.compile("(?iu)^(?:introduction|introducci[oó]n|prologue|pr[oó]logo|preface|prefacio|epilogue|ep[ií]logo|conclusion|conclusi[oó]n|afterword|acknowledgments|agradecimientos)(?:\\s*[:—–-]\\s*.*)?$");
    private static final Pattern CONTENTS=Pattern.compile("(?iu)^(?:table of contents|contents|contenido|[ií]ndice|sommaire|cuprins)\\s*$");
    private static final Pattern BACK=Pattern.compile("(?iu)^(?:notes|notas(?: al final)?|endnotes|footnotes|references|referencias(?: bibliogr[aá]ficas)?|bibliograf[ií]a|bibliography|[ií]ndice anal[ií]tico|index|works cited)\\s*[:.]?$");
    private static final Pattern CITATION=Pattern.compile("(?iu)^(?:este p[aá]rrafo|esta l[ií]nea|esta frase|esta cita|this paragraph|this line|this quote|see(?: also)?|cf|ibid|op[.] cit|ibíd|cited in|quoted in|footnote|nota al pie|citado en|v[eé]ase|consultado|retrieved|adaptado|adapted)\\b.*");
    private static final Pattern SOURCE=Pattern.compile("(?iu).*(?:\\b(?:pp?|vol|ed|fig)\\.\\s*\\d|\\bet al\\b|\\b(?:doi|isbn)\\b|https?://|\\.{3,}\\s*\\d+\\s*$|\\b\\p{L}+,\\s*\\p{L}\\.).*");
    private static String tidy(String s){return s.replaceAll("\\s+"," ").trim();}
    private static String norm(String s){return Normalizer.normalize(s,Normalizer.Form.NFD).replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+"," ").trim();}
    static boolean heading(String s){
        if(s.length()<2||s.length()>170||SOURCE.matcher(s).matches())return false;
        if(EXPLICIT.matcher(s).matches()||FRONT.matcher(s).matches())return true;
        Matcher number=NUMBER.matcher(s);
        if(!number.matches())return false;
        String title=number.group(2);
        return title.split("\\s+").length<=16&&!title.matches(".*[.!?]$")&&!CITATION.matcher(title).matches()
            &&!title.matches("(?iu).*(?:https?://|www\\.|\\b(?:doi|isbn)\\b|\\b(?:18|19|20)\\d{2}\\b|[«»“”]).*");
    }
    private static String key(String s){
        String n=norm(s);
        Matcher m=Pattern.compile("^(chapter|capitulo|chapitre|capitolul|capitol|kapitel) ([0-9]+|[ivxlcdm]+)\\b").matcher(n);
        if(m.find())return "chapter "+m.group(2);
        m=NUMBER.matcher(s);
        if(m.matches())return "chapter "+m.group(1);
        return n;
    }
    private static void add(List<Entry> found,String title,int index,List<String> passages){
        if(index<0||index>=passages.size())return;
        String needle=norm(title),actual=norm(passages.get(index));
        // Do not clamp a failed source mapping to the last sentence.
        if(!(actual.equals(needle)||actual.startsWith(needle+" ")||(" "+actual+" ").contains(" "+needle+" ")))return;
        for(int i=found.size()-1;i>=0&&found.get(i).position>=index;i--){
            Entry old=found.get(i);
            if(old.position==index&&key(old.title).equals(key(title)))return;
        }
        found.add(new Entry(index,title));
    }
    static List<Entry> scan(String raw,List<String> passages){
        if(passages.isEmpty())return Collections.emptyList();
        List<Entry> candidates=new ArrayList<>();
        int offset=0,toc=-1,back=-1;
        for(String block:raw.replace("\r","").split("\\n\\s*\\n")){
            List<String> parts=Passages.split(block);
            if(parts.isEmpty())continue;
            if(offset+parts.size()>passages.size())return Collections.emptyList();
            int next=0;
            String[] rows=block.split("\\n");
            for(int j=0;j<rows.length;j++){
                String line=tidy(rows[j]);
                if(line.matches("\\d{1,3}[.)]?")&&j+1<rows.length)line+=" "+tidy(rows[j+1]);
                boolean contents=CONTENTS.matcher(line).matches(),end=BACK.matcher(line).matches();
                if(!contents&&!end&&!heading(line))continue;
                String needle=norm(line);
                for(int k=next;k<parts.size();k++){
                    String match=norm(parts.get(k));
                    if(match.equals(needle)||match.startsWith(needle+" ")||(" "+match+" ").contains(" "+needle+" ")){
                        int index=offset+k;
                        if(contents&&toc<0&&index<Math.max(80,passages.size()/5))toc=index;
                        else if(end&&back<0&&(index>passages.size()/2||line.matches("(?iu)(bibliography|works cited|bibliograf[ií]a|references|referencias)[:.]?")&&!candidates.isEmpty()))back=index;
                        else if(!contents&&!end)add(candidates,line,index,passages);
                        next=k;break;
                    }
                }
            }
            for(int k=0;k<parts.size();k++){
                String p=parts.get(k);
                if(heading(p)&&!p.matches(".*[.!?]$"))add(candidates,p,offset+k,passages);
            }
            offset+=parts.size();
        }
        if(offset!=passages.size())return Collections.emptyList();
        candidates.sort(Comparator.comparingInt(e->e.position));
        final int cutoff=back;
        if(cutoff>=0)candidates.removeIf(e->e.position>=cutoff);
        // Contents entries are usually a tightly packed run. Remove only the early
        // entries for which a matching title also occurs in the body.
        int boundary=-1;
        if(toc>=0){
            boundary=toc;
            for(Entry e:candidates){
                if(e.position<=toc)continue;
                if(e.position-boundary>6||e.position-toc>Math.max(35,Math.min(120,passages.size()/8)))break;
                boundary=e.position;
            }
        }else if(candidates.size()>=3){
            int first=candidates.get(0).position;
            if(first<Math.max(30,passages.size()/10)){
                int last=first,count=0;
                for(Entry e:candidates){if(e.position-last>4||e.position-first>40)break;last=e.position;count++;}
                if(count>=3)boundary=last;
            }
        }
        // A short book can fit entirely inside the TOC window. A repeated first
        // heading after prose marks the start of the body, even with a changed subtitle.
        if(toc>=0){
            Set<String> seen=new HashSet<>();
            for(Entry e:candidates)if(e.position>toc&&e.position<=boundary){
                if(!seen.add(key(e.title))){boundary=e.position-1;break;}
            }
        }
        Map<String,Entry> found=new LinkedHashMap<>();
        for(Entry e:candidates){
            if(e.position<=boundary){
                boolean later=false;
                for(Entry other:candidates)if(other.position>boundary&&key(other.title).equals(key(e.title))){later=true;break;}
                if(later)continue;
            }
            // Never replace a real chapter with a later endnote of the same number.
            String k=key(e.title);
            if(!found.containsKey(k))found.put(k,e);
        }
        List<Entry> result=new ArrayList<>(found.values());
        result.sort(Comparator.comparingInt(e->e.position));
        List<Entry> unique=new ArrayList<>();
        for(Entry e:result)if(unique.isEmpty()||unique.get(unique.size()-1).position!=e.position)unique.add(e);
        return Collections.unmodifiableList(unique);
    }
}

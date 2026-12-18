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
    private static String tidy(String s){return s.replaceAll("\\s+"," ").trim();}
    private static String norm(String s){return Normalizer.normalize(s,Normalizer.Form.NFD).replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+"," ").trim();}
    private static boolean heading(String s){
        if(s.length()<2||s.length()>170)return false;
        if(EXPLICIT.matcher(s).matches()||FRONT.matcher(s).matches())return true;
        return NUMBER.matcher(s).matches()&&!s.matches(".*[.!?]$");
    }
    private static String key(String s){
        String n=norm(s);
        Matcher m=Pattern.compile("^(chapter|capitulo|chapitre|capitolul|capitol|kapitel) ([0-9]+|[ivxlcdm]+)\\b").matcher(n);
        if(m.find())return "chapter "+m.group(2);
        m=NUMBER.matcher(s);
        if(m.matches())return "chapter "+m.group(1);
        return n;
    }
    private static void add(Map<String,Entry> found,String title,int index){
        String k=key(title);
        Entry old=found.get(k);
        // A repeated heading after a table of contents is the actual chapter.
        if(old==null||index>old.position)found.put(k,new Entry(index,title));
    }
    static List<Entry> scan(String raw,List<String> passages){
        if(passages.isEmpty())return Collections.emptyList();
        Map<String,Entry> found=new LinkedHashMap<>();
        int offset=0;
        for(String block:raw.replace("\r","").split("\\n\\s*\\n")){
            List<String> parts=Passages.split(block);
            if(parts.isEmpty())continue;
            int next=0;
            String[] rows=block.split("\\n");
            for(int j=0;j<rows.length;j++){
                String line=tidy(rows[j]);
                if(!heading(line))continue;
                // Match headings to existing passage positions, including wrapped headings.
                String needle=norm(line);
                if(needle.isEmpty())continue;
                for(int k=next;k<parts.size();k++){
                    String match=norm(parts.get(k));
                    if(match.startsWith(needle+" ")||match.equals(needle)||(" "+match+" ").contains(" "+needle+" ")){
                        add(found,line,Math.min(passages.size()-1,offset+k));next=k;break;
                    }
                    if(needle.startsWith(match+" ")&&k+1<parts.size()&&match.length()>10){
                        add(found,line,Math.min(passages.size()-1,offset+k));next=k;break;
                    }
                }
            }
            for(int k=0;k<parts.size();k++){
                String p=parts.get(k);
                if(heading(p)&&!p.matches(".*[.!?]$"))add(found,p,Math.min(passages.size()-1,offset+k));
            }
            offset+=parts.size();
        }
        // PDF imports may put multiple TOC entries in one passage. Match actual
        // numbered chapter headings in the body; never create targets for TOC guesses.
        List<Entry> result=new ArrayList<>(found.values());
        result.sort(Comparator.comparingInt(e->e.position));
        // Remove isolated early index entries when a later numbered run is present.
        int toc=-1;
        for(int i=0;i<Math.min(passages.size(),80);i++)if(CONTENTS.matcher(tidy(passages.get(i))).matches()){toc=i;break;}
        if(toc>=0){
            final int start=toc;
            int boundary=toc;
            for(Entry e:result)if(e.position>toc+1&&e.position<toc+35)boundary=Math.max(boundary,e.position);
            final int end=boundary;
            if(result.stream().anyMatch(e->e.position>end+10))result.removeIf(e->e.position>start&&e.position<=end);
        }
        List<Entry> unique=new ArrayList<>();
        for(Entry e:result)if(unique.isEmpty()||unique.get(unique.size()-1).position!=e.position)unique.add(e);
        return Collections.unmodifiableList(unique);
    }
}

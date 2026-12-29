package app.folio;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

/** Index over existing sentence positions; never changes bookmarks or recordings. */
final class Chapters {
    static final class Entry {
        final int position; final String title; final String book;
        Entry(int position,String title){this(position,title,null);}
        Entry(int position,String title,String book){this.position=position;this.title=title;this.book=book;}
    }
    private static final Pattern EXPLICIT=Pattern.compile("(?iu)^(?:chapter|cap[ií]tulo|chapitre|capitol(?:ul)?|kapitel|part(?:e|ie)?|book|libro)\\s+(?:\\d{1,3}|[ivxlcdm]{1,10}|one|two|three|four|five|six|seven|eight|nine|ten|uno|dos|tres|cuatro|cinco)\\b.*");
    private static final Pattern CAP=Pattern.compile("(?iu)^c\\s*a\\s*p\\s*\\.?\\s+([0-9]{1,3}|[ivxlcdm](?:\\s*[ivxlcdm]){0,9})\\s*[.]?$");
    private static final Pattern COLUMN_GAP=Pattern.compile("[ \\u00a0]{2,}|\\t+");
    private static final Pattern ROMAN=Pattern.compile("m{0,3}(cm|cd|d?c{0,3})(xc|xl|l?x{0,3})(ix|iv|v?i{0,3})");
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
        if(EXPLICIT.matcher(s).matches()||!capNumber(s).isEmpty()||FRONT.matcher(s).matches())return true;
        Matcher number=NUMBER.matcher(s);
        if(!number.matches())return false;
        String title=number.group(2);
        return title.split("\\s+").length<=16&&!title.matches(".*[.!?]$")&&!CITATION.matcher(title).matches()
            &&!title.matches("(?iu).*(?:https?://|www\\.|\\b(?:doi|isbn)\\b|\\b(?:18|19|20)\\d{2}\\b|[«»“”]).*");
    }
    private static int number(String s){
        Matcher m=Pattern.compile("(?iu)^(?:(?:chapter|cap[ií]tulo|chapitre|capitol(?:ul)?|kapitel)\\s+)?(\\d{1,3})(?:\\b|[.)])").matcher(s);
        return m.find()?Integer.parseInt(m.group(1)):-1;
    }
    private static boolean compatible(String a,String b){
        String x=norm(a),y=norm(b);
        return x.equals(y)||x.startsWith(y+" ")||y.startsWith(x+" ")||
            (x.matches("(?iu)(chapter|capitulo|chapitre|capitol|kapitel) \\d+")&&number(a)==number(b));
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
    private static String capNumber(String title){
        Matcher match=CAP.matcher(title);
        if(!match.matches())return "";
        String number=norm(match.group(1)).replace(" ","");
        return number.matches("[0-9]+")||ROMAN.matcher(number).matches()?number:"";
    }
    // Only recognize complete, standalone names, not names mentioned in prose.
    // Keep the source spelling as the displayed label.
    private static final Pattern BIBLE_BOOK=Pattern.compile("(?iu)^(?:(?:cartea|book|libro|libro de|cartea lui|cartea a) )?(?:(?:[1-4]|i{1,3}|iv|prim[au]|al doilea|a doua|first|second|third|primera|segunda) )?(?:genesis|exodus|leviticus|numbers|deuteronomy|joshua|judges|ruth|samuel|kings|chronicles|ezra|nehemiah|esther|job|psalms?|proverbs|ecclesiastes|isaiah|jeremiah|lamentations|ezekiel|daniel|hosea|joel|amos|obadiah|jonah|micah|nahum|habakkuk|zephaniah|haggai|zechariah|malachi|matthew|mark|luke|john|acts|romans|corinthians|galatians|ephesians|philippians|colossians|thessalonians|timothy|titus|philemon|hebrews|james|peter|jude|revelation|facerea|geneza|iesirea|exodul|leviticul|numerii|deuteronomul|iosua|judecatori|rut|regi|imparati|cronici|psalmi|psalmii|pildele|eclesiastul|isaia|ieremia|iezechiel|daniel|osea|ioil|iona|miheia|matei|marcu|luca|ioan|faptele apostolilor|romani|corinteni|galateni|efeseni|filipeni|coloseni|tesaloniceni|timotei|evrei|iacov|petru|apocalipsa|genesis|exodo|levitico|numeros|deuteronomio|josue|jueces|reyes|cronicas|salmos|proverbios|isaias|jeremias|ezequiel|oseas|jonas|mateo|marcos|lucas|juan|hechos|romanos|corintios|galatas|efesios|filipenses|colosenses|hebreos|santiago|pedro|apocalipsis)$");
    private static List<Entry> groupCaps(String raw,List<Entry> caps){
        List<Entry> headings=new ArrayList<>();
        int offset=0;
        for(String block:raw.replace("\r","").split("\\n\\s*\\n")){
            List<String> parts=Passages.split(block);
            int from=0;
            for(String row:block.split("\\n")){
                String title=tidy(row), normalized=norm(title);
                if(!BIBLE_BOOK.matcher(normalized).matches())continue;
                for(int k=from;k<parts.size();k++){
                    String part=norm(parts.get(k));
                    if((" "+part+" ").contains(" "+normalized+" ")){
                        headings.add(new Entry(offset+k,title));from=k;break;
                    }
                }
            }
            offset+=parts.size();
        }
        List<Entry> grouped=new ArrayList<>();
        String active=null,previousNumber=""; int h=0,groups=0,previousPosition=-1;
        for(Entry cap:caps){
            String candidate=active;
            boolean changedHeading=false;
            while(h<headings.size()&&headings.get(h).position<=cap.position){
                Entry heading=headings.get(h++);
                if(candidate!=null&&!norm(candidate).equals(norm(heading.title))){
                    if(heading.position<=previousPosition||changedHeading)return caps;
                    changedHeading=true;
                }
                candidate=heading.title;
            }
            String number=capNumber(cap.title);
            boolean first=number.equals("i")||number.equals("1");
            boolean changed=candidate!=null&&(active==null||!norm(candidate).equals(norm(active)));
            if(candidate==null||(changed&&!first)||(!changed&&first&&!previousNumber.isEmpty()&&!previousNumber.equals("i")&&!previousNumber.equals("1")))return caps;
            if(changed){active=candidate;groups++;}
            grouped.add(new Entry(cap.position,cap.title,active));previousNumber=number;previousPosition=cap.position;
        }
        return groups>=2?Collections.unmodifiableList(grouped):caps;
    }
    private static void collectCapHeadings(String block,List<String> parts,int offset,List<Entry> found){
        String flattened=tidy(block);
        int passage=0,end=0,rowStart=0;
        for(String row:block.split("\\n")){
            String line=tidy(row);
            if(line.isEmpty())continue;
            // OCR can preserve a wide gap between a heading and the other column.
            // Check complete column fragments, never an arbitrary phrase in prose.
            String[] fragments=capNumber(line).isEmpty()?COLUMN_GAP.split(row.trim()):new String[]{line};
            int searchFrom=0;
            for(String fragment:fragments){
                String title=tidy(fragment);
                if(title.isEmpty())continue;
                int start=line.indexOf(title,searchFrom);
                if(start<0)break;
                searchFrom=start+title.length();
                if(capNumber(title).isEmpty())continue;
                while(end<=rowStart+start&&passage<parts.size()){
                    String part=parts.get(passage++);
                    int at=flattened.indexOf(part,end);
                    if(at<0)return;
                    end=at+part.length();
                }
                if(end>rowStart+start)found.add(new Entry(offset+passage-1,title));
            }
            rowStart+=line.length()+1;
        }
    }
    static List<Entry> scan(String raw,List<String> passages){
        if(passages.isEmpty())return Collections.emptyList();
        List<Entry> candidates=new ArrayList<>(),capChapters=new ArrayList<>();
        int offset=0,toc=-1,back=-1;
        for(String block:raw.replace("\r","").split("\\n\\s*\\n")){
            List<String> parts=Passages.split(block);
            if(parts.isEmpty())continue;
            if(offset+parts.size()>passages.size())return Collections.emptyList();
            collectCapHeadings(block,parts,offset,capChapters);
            int next=0;
            String[] rows=block.split("\\n");
            for(int j=0;j<rows.length;j++){
                String line=tidy(rows[j]);
                if(j>0&&!EXPLICIT.matcher(line).matches()&&!CAP.matcher(line).matches()&&!FRONT.matcher(line).matches()&&!CONTENTS.matcher(line).matches()&&!BACK.matcher(line).matches()&&!heading(tidy(rows[j-1])))continue;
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
            // Only source headings, never arbitrary sentence fragments.
            offset+=parts.size();
        }
        if(offset!=passages.size())return Collections.emptyList();
        // Explicit CAP headings provide stronger evidence than numbered verses.
        // Preserve repeated chapter numbers after a different chapter, as books restart.
        if(!capChapters.isEmpty()){
            List<Entry> result=new ArrayList<>();
            String previous="";
            for(Entry e:capChapters){
                if(back>=0&&e.position>=back)break;
                String current=capNumber(e.title);
                if(!current.equals(previous)&&(result.isEmpty()||result.get(result.size()-1).position!=e.position)){
                    result.add(e);
                    previous=current;
                }
            }
            if(result.size()>=2)return groupCaps(raw,Collections.unmodifiableList(result));
            if(!result.isEmpty()){
                candidates.removeIf(e->CAP.matcher(e.title).matches());
                candidates.addAll(result);
            }
        }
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
        // A numbered chapter sequence must begin at one and move forward in the body.
        // Prefer title agreement with the early contents, not just a matching number.
        Map<Integer,List<Entry>> numbered=new TreeMap<>();
        Map<Integer,List<Entry>> contentsTitles=new HashMap<>();
        for(Entry e:candidates){
            int number=number(e.title);
            if(number<1)continue;
            if(e.position<=boundary)contentsTitles.computeIfAbsent(number,k->new ArrayList<>()).add(e);
            else numbered.computeIfAbsent(number,k->new ArrayList<>()).add(e);
        }
        List<Entry> sequence=new ArrayList<>();
        int previous=boundary;
        for(int num=1;num<=999;num++){
            List<Entry> options=numbered.get(num);
            if(options==null)continue;
            Entry best=null;int score=-1;
            for(Entry e:options){
                if(e.position<=previous)continue;
                int quality=EXPLICIT.matcher(e.title).matches()?2:0;
                List<Entry> titles=contentsTitles.get(num);
                if(titles!=null){
                    boolean match=false;
                    for(Entry title:titles)if(compatible(title.title,e.title)){match=true;break;}
                    if(!match)continue;
                    quality+=8;
                }
                // A gap is allowed only for a heading with strong independent evidence.
                int expected=sequence.isEmpty()?1:number(sequence.get(sequence.size()-1).title)+1;
                if(num!=expected&&quality==0)continue;
                if(quality>score){best=e;score=quality;}
            }
            if(best==null)continue;
            List<Entry> titles=contentsTitles.get(num);
            if(titles!=null)for(Entry title:titles)if(compatible(title.title,best.title)&&title.title.length()>best.title.length())best=new Entry(best.position,title.title);
            sequence.add(best);previous=best.position;
        }
        if(!sequence.isEmpty()){
            List<Entry> clean=new ArrayList<>(sequence);
            int first=sequence.get(0).position,last=sequence.get(sequence.size()-1).position;
            Set<String> seenFront=new HashSet<>();
            for(Entry e:candidates){
                if(e.position<=boundary||number(e.title)>0)continue;
                String title=norm(e.title);
                boolean front=title.matches("^(introduction|introduccion|prologue|prologo|preface|prefacio)( .*|$)");
                boolean end=title.matches("^(epilogue|epilogo|conclusion|afterword|acknowledgments|agradecimientos)( .*|$)");
                if((front&&e.position<first||end&&e.position>last||EXPLICIT.matcher(e.title).matches()||!capNumber(e.title).isEmpty())&&seenFront.add(key(e.title)))clean.add(e);
            }
            clean.sort(Comparator.comparingInt(e->e.position));
            return Collections.unmodifiableList(clean);
        }
        Map<String,Entry> found=new LinkedHashMap<>();
        for(Entry e:candidates){
            if(number(e.title)>0&&!EXPLICIT.matcher(e.title).matches())continue;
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

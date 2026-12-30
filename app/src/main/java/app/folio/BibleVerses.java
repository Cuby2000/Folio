package app.folio;

import java.util.*;
import java.util.regex.*;

/** Verse layout and speech text over the original sentence indices. */
final class BibleVerses {
    static final BibleVerses EMPTY=new BibleVerses(Collections.emptyList(),Collections.emptyList(),new BitSet(),Collections.emptyMap());
    private static final Pattern REFERENCE=Pattern.compile("^(?:(.{1,45}?)\\s+)??(\\d{1,3}):([0-9]{1,3})(?:\\s+|$)");
    private static final Pattern NUMBER=Pattern.compile("(?<!\\S)([0-9]{1,3})(?:[.)])?(?=\\s+\\p{L}|$)");
    private final List<String> display,speech;
    private final BitSet starts;
    private final Map<Integer,List<Label>> labels;
    static final class Label {
        final int from,to,number;
        Label(int from,int to,int number){this.from=from;this.to=to;this.number=number;}
    }
    List<Label> labels(int sentence){return labels.getOrDefault(sentence,Collections.emptyList());}

    private BibleVerses(List<String> display,List<String> speech,BitSet starts,Map<Integer,List<Label>> labels){
        this.display=display;this.speech=speech;this.starts=starts;this.labels=labels;
    }
    boolean active(){return !display.isEmpty();}
    String display(int i,String original){return active()?display.get(i):original;}
    List<String> speech(List<String> original){return active()?speech:original;}
    boolean starts(int i){return starts.get(i);}
    boolean changed(int i,String original){return active()&&!original.equals(speech.get(i));}

    private static final class Marker {
        final int at,end,number,chapter;
        final boolean explicit,lineStart;
        boolean keep;
        Marker(int at,int end,int number,int chapter,boolean explicit,boolean lineStart){
            this.at=at;this.end=end;this.number=number;this.chapter=chapter;
            this.explicit=explicit;this.lineStart=lineStart;this.keep=explicit;
        }
    }

    static BibleVerses analyze(String raw,List<String> passages,List<Chapters.Entry> index){
        if(index.isEmpty()||!index.get(0).bible||passages.isEmpty())return EMPTY;
        List<Marker> marks=new ArrayList<>(),numbers=new ArrayList<>();
        int offset=0,chapter=0;
        for(String row:raw.replace("\r","").split("\n",-1)){
            String line=row.trim();
            int heading=Chapters.bibleHeadingEnd(line);
            if(heading>0){
                marks.add(new Marker(offset,offset+compact(line,heading),-Chapters.bibleChapterLabel(line.substring(0,heading)),chapter,true,true));
                chapter++;
            }
            String body=line.substring(heading);
            Matcher ref=REFERENCE.matcher(body.trim());
            int first=heading;
            while(first<line.length()&&line.charAt(first)<=' ')first++;
            if(ref.find()&&(ref.group(1)==null||Chapters.bibleBookLabel(ref.group(1)))){
                int start=offset+compact(line,first);
                first+=ref.end();
                marks.add(new Marker(start,offset+compact(line,first),Integer.parseInt(ref.group(3)),chapter,true,true));
            }else{
                Matcher number=NUMBER.matcher(line);
                number.region(first,line.length());
                while(number.find()){
                    int n=Integer.parseInt(number.group(1));
                    if(n<1||n>176)continue;
                    boolean lineStart=number.start()==first;
                    Marker marker=new Marker(offset+compact(line,number.start()),offset+compact(line,number.end()),
                        n,chapter,lineStart&&number.end()>number.end(1),lineStart);
                    numbers.add(marker);
                }
            }
            offset+=compact(row,row.length());
        }
        // Bare numbers can be quantities. Only infer a verse when a nearby
        // sequence supports it. Interior OCR artifacts require three in a row.
        for(int i=0;i<numbers.size();i++){
            Marker a=numbers.get(i);
            int j=next(numbers,i);
            if(j<0)continue;
            Marker b=numbers.get(j);
            int k=next(numbers,j);
            if(a.lineStart&&b.lineStart||k>=0){
                a.keep=b.keep=true;
                if(k>=0)numbers.get(k).keep=true;
            }
        }
        for(Marker n:numbers)if(n.keep)marks.add(n);
        marks.sort(Comparator.comparingInt(m->m.at));

        List<String> shown=new ArrayList<>(passages),spoken=new ArrayList<>(passages);
        BitSet starts=new BitSet();
        Map<Integer,List<Label>> labels=new HashMap<>();
        int start=0,pending=0;
        for(int i=0;i<passages.size();i++){
            String original=passages.get(i);
            int end=start+compact(original,original.length());
            StringBuilder view=null,voice=null;
            while(pending<marks.size()&&marks.get(pending).at<end){
                Marker mark=marks.get(pending);
                if(mark.end>start){
                    int from=charAt(original,Math.max(0,mark.at-start));
                    int to=charAt(original,Math.min(end,mark.end)-start);
                    if(voice==null)voice=new StringBuilder(original);
                    for(int k=from;k<to;k++)voice.setCharAt(k,' ');
                    if(mark.number!=0&&mark.at>=start){
                        int endOfLabel=to;
                        while(endOfLabel>from&&original.charAt(endOfLabel-1)==' ')endOfLabel--;
                        if(endOfLabel>from)labels.computeIfAbsent(i,k->new ArrayList<>()).add(new Label(from,endOfLabel,mark.number));
                        if(from==0)starts.set(i);
                        else if(original.charAt(from-1)==' '){
                            if(view==null)view=new StringBuilder(original);
                            view.setCharAt(from-1,'\n');
                        }
                        if(mark.number<0&&endOfLabel<original.length()&&original.charAt(endOfLabel)==' '){
                            if(view==null)view=new StringBuilder(original);
                            view.setCharAt(endOfLabel,'\n');
                        }
                    }
                }
                if(mark.end>end)break;
                pending++;
            }
            if(view!=null)shown.set(i,view.toString());
            if(voice!=null)spoken.set(i,voice.toString().replaceAll(" +"," ").trim());
            start=end;
        }
        return new BibleVerses(Collections.unmodifiableList(shown),Collections.unmodifiableList(spoken),starts,labels);
    }

    private static int next(List<Marker> marks,int i){
        Marker a=marks.get(i);
        for(int j=i+1;j<marks.size();j++){
            Marker b=marks.get(j);
            if(b.chapter!=a.chapter||b.at-a.at>950)return -1;
            if(b.number==a.number+1)return j;
            if(b.lineStart)return -1;
        }
        return -1;
    }
    private static int compact(String text,int end){
        int count=0;
        for(int i=0;i<end;i++)if(text.charAt(i)>' ')count++;
        return count;
    }
    private static int charAt(String text,int count){
        int offset=0;
        while(offset<text.length()){
            if(text.charAt(offset)>' '&&count--==0)break;
            offset++;
        }
        return offset;
    }
}

package app.folio;

import android.content.Context;
import java.io.*;
import java.util.*;

/** Original page locations for individually recognized chapter headings. */
final class PdfScanIndex {
    // Printed pages in the 935-page București scan. Two front pages precede page 1.
    private static final Map<String,Integer> BUCURESTI_OPENINGS=new LinkedHashMap<>();
    static {
        BUCURESTI_OPENINGS.put("Leviticus",70);
        BUCURESTI_OPENINGS.put("Deuteronomy",124);
        BUCURESTI_OPENINGS.put("Matthew",751);
        BUCURESTI_OPENINGS.put("Mark",774);
        BUCURESTI_OPENINGS.put("Romans",855);
    }

    static final class Heading {
        final int number,page;
        final float top;
        Heading(int number,int page,float top){this.number=number;this.page=page;this.top=top;}
    }

    private static String name(String book){return "pdf-scan-"+book;}
    static void clear(Context context,String book){context.deleteFile(name(book));}
    static long stamp(Context context,String book){return new File(context.getFilesDir(),name(book)).lastModified();}

    static void save(Context context,String book,List<Heading> hits){
        if(hits.isEmpty())return;
        try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(context.openFileOutput(name(book),0)))){
            out.writeInt(hits.size());
            for(Heading hit:hits){
                out.writeInt(hit.number);out.writeInt(hit.page);out.writeFloat(hit.top);
            }
        }catch(IOException ignored){clear(context,book);}
    }

    static Map<String,Heading> recoverBookOpenings(File original,List<Chapters.Entry> entries,PdfPageMap pages){
        if(pages.total==0||entries.isEmpty()||!entries.get(0).bible)return Collections.emptyMap();
        boolean completeScan=pages.total==935&&entries.stream().anyMatch(
            e->e.level==2&&e.title.equals("Facerea"));
        Set<String> booksWithOpening=new HashSet<>();
        Map<String,Set<Integer>> candidates=new LinkedHashMap<>();
        String key=null;
        for(Chapters.Entry entry:entries){
            if(entry.level==2){
                key=Chapters.bibleBookKey(entry.title);
                if(!BUCURESTI_OPENINGS.containsKey(key)||!entry.title.equals(Chapters.romanianBookTitle(key)))continue;
                int page=pages.at(entry.position)-1;
                Set<Integer> nearby=candidates.computeIfAbsent(key,k->new LinkedHashSet<>());
                for(int from=Math.max(0,page-2);from<=page;from++)nearby.add(from);
            }
            else if(key!=null&&entry.title.equals("1"))booksWithOpening.add(key);
        }
        if(completeScan)BUCURESTI_OPENINGS.forEach((book,printed)->
            candidates.computeIfAbsent(book,k->new LinkedHashSet<>()).add(printed+1));
        candidates.keySet().removeAll(booksWithOpening);
        if(candidates.isEmpty())return Collections.emptyMap();
        Map<String,Heading> found=new LinkedHashMap<>();
        try(PdfOcr ocr=new PdfOcr(original)){
            for(Map.Entry<String,Set<Integer>> candidate:candidates.entrySet()){
                for(int page:candidate.getValue()){
                    Heading heading=ocr.findBookOpening(candidate.getKey(),page,pages.total);
                    if(heading==null)continue;
                    found.put(candidate.getKey(),heading);
                    break;
                }
            }
        }catch(InterruptedException error){Thread.currentThread().interrupt();}
        catch(RuntimeException|LinkageError error){
            android.util.Log.w("Folio","Could not verify Bible book openings",error);
        }
        return found;
    }

    static List<Chapters.Entry> addVerifiedOpenings(List<Chapters.Entry> entries,PdfPageMap pages,
                                                  Map<String,Heading> openings){
        if(openings.isEmpty())return entries;
        List<Chapters.Entry> result=new ArrayList<>(entries);
        for(Map.Entry<String,Heading> verified:openings.entrySet()){
            String key=verified.getKey();
            Heading opening=verified.getValue();
            Chapters.Entry chapter=new Chapters.Entry(-1,"1",3,true,0,opening.page,opening.top);
            int insertion=result.size(),book=-1;
            for(int i=0;i<result.size();i++){
                Chapters.Entry entry=result.get(i);
                if(entry.level!=2)continue;
                if(key.equals(Chapters.bibleBookKey(entry.title))){book=i;break;}
                int page=entry.pdfPage>=0?entry.pdfPage:pages.at(entry.position)-1;
                if(page>opening.page&&insertion==result.size())insertion=i;
            }
            if(book<0){
                result.add(insertion,new Chapters.Entry(-1,Chapters.romanianBookTitle(key),2,true,0,opening.page,opening.top));
                result.add(insertion+1,chapter);
            }else if(book+1==result.size()||result.get(book+1).level!=3||!result.get(book+1).title.equals("1")){
                result.add(book+1,chapter);
            }
        }
        return result;
    }

    static List<Chapters.Entry> apply(Context context,String book,List<Chapters.Entry> entries,PdfPageMap pages){
        if(entries.isEmpty()||!entries.get(0).bible||pages.total==0)return entries;
        List<Heading> hits=new ArrayList<>();
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(context.openFileInput(name(book))))){
            int size=in.readInt();
            if(size<0||size>50_000)return entries;
            for(int i=0;i<size;i++){
                int number=in.readInt(),page=in.readInt();float y=in.readFloat();
                if(number>0&&number<=150&&page>=0&&page<pages.total&&Float.isFinite(y)&&y>=0&&y<=1)
                    hits.add(new Heading(number,page,y));
            }
        }catch(IOException error){return entries;}
        return apply(entries,pages,hits);
    }

    static List<Chapters.Entry> apply(List<Chapters.Entry> entries,PdfPageMap pages,List<Heading> hits){
        if(hits.isEmpty()||pages.total==0)return entries;
        Map<Integer,List<Heading>> byNumber=new HashMap<>();
        for(Heading hit:hits)byNumber.computeIfAbsent(hit.number,k->new ArrayList<>()).add(hit);
        List<Chapters.Entry> result=new ArrayList<>();
        Chapters.Entry book=null,last=null;
        for(Chapters.Entry entry:entries){
            if(entry.level==2){book=entry;last=null;}
            if(book!=null&&entry.level==3&&entry.position>=0){
                int next=Integer.parseInt(entry.title);
                int previous=last==null?0:Integer.parseInt(last.title);
                int end=pages.at(entry.position)-1;
                if(next==2&&last==null&&Chapters.norm(book.title).matches("facerea|geneza|genesis"))
                    add(result,byNumber,1,Math.max(0,end-2),end);
                else if(last!=null&&next>previous+1&&next-previous<=5){
                    int start=pages.at(last.position)-1;
                    for(int missing=previous+1;missing<next;missing++)add(result,byNumber,missing,start,end);
                }
                last=entry;
            }
            result.add(entry);
        }
        return result;
    }

    private static void add(List<Chapters.Entry> out,Map<Integer,List<Heading>> hits,int number,int from,int to){
        Heading only=null;
        for(Heading hit:hits.getOrDefault(number,Collections.emptyList())){
            if(hit.page<from||hit.page>to)continue;
            if(only!=null&&(only.page!=hit.page||Math.abs(only.top-hit.top)>.025f))return;
            only=hit;
        }
        if(only!=null)out.add(new Chapters.Entry(-1,Integer.toString(number),3,true,0,only.page,only.top));
    }
}

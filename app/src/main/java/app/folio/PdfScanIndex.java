package app.folio;

import android.content.Context;
import java.io.*;
import java.util.*;

/** Original page locations for individually recognized chapter headings. */
final class PdfScanIndex {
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

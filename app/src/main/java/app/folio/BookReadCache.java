package app.folio;

import android.content.Context;
import android.util.AtomicFile;
import java.io.*;
import java.util.*;

/** Derived reader data. The original text and recording identity stay unchanged. */
final class BookReadCache {
    private static final int VERSION=5;
    static final class Book {
        final List<String> lines;
        final List<Chapters.Entry> chapters;
        final BibleVerses bible;
        final String signature,language;
        final PdfPageMap pages;
        Book(List<String> lines,List<Chapters.Entry> chapters,BibleVerses bible,
             String signature,String language,PdfPageMap pages){
            this.lines=lines;this.chapters=chapters;this.bible=bible;
            this.signature=signature;this.language=language;this.pages=pages;
        }
    }
    private static File cache(Context c,String id){return new File(c.getCacheDir(),"reader-"+id+".index");}
    static void clear(Context c,String id){new AtomicFile(cache(c,id)).delete();}

    static Book load(Context c,String id) throws IOException {
        File text=new File(c.getFilesDir(),id);
        if(!text.isFile())return build(c,id,"",null);
        File original=new File(c.getFilesDir(),"original-"+id+".pdf");
        File outline=new File(c.getFilesDir(),"outline-"+id);
        String stamp=Locale.getDefault().toLanguageTag()+":"+text.length()+":"+text.lastModified()+":"+
            original.length()+":"+original.lastModified()+":"+outline.lastModified()+":"+
            new File(c.getFilesDir(),"pdfpages-"+id).lastModified()+":"+PdfScanIndex.stamp(c,id);
        AtomicFile target=new AtomicFile(cache(c,id));
        if(target.getBaseFile().length()<100_000_000L){
            try(DataInputStream in=new DataInputStream(new BufferedInputStream(target.openRead()))){
                if(in.readInt()!=VERSION||!stamp.equals(in.readUTF()))throw new IOException("Stale reader cache");
                String signature=in.readUTF(),language=in.readUTF();
                int n=count(in,2_000_000);
                List<String> lines=new ArrayList<>(n);
                for(int i=0;i<n;i++)lines.add(in.readUTF());
                int entries=count(in,100_000);
                List<Chapters.Entry> chapters=new ArrayList<>(entries);
                for(int i=0;i<entries;i++){
                    int position=in.readInt();String title=in.readUTF();int level=in.readInt();
                    boolean bible=in.readBoolean();int character=in.readInt(),page=in.readInt();float top=in.readFloat();
                    String book=in.readBoolean()?in.readUTF():null;
                    if(position< -1||position>=n||level<0||level>20||character<0||
                        position>=0&&character>lines.get(position).length()||page< -1||
                        !Float.isFinite(top)||top<0||top>1)throw new IOException("Invalid cached chapter");
                    chapters.add(book==null?new Chapters.Entry(position,title,level,bible,character,page,top):
                        new Chapters.Entry(position,title,level,book));
                }
                BibleVerses bible=BibleVerses.read(in,lines);
                if(in.read()!=-1)throw new IOException("Trailing reader data");
                return new Book(lines,chapters,bible,signature,language,PdfPageMap.load(c,id,n));
            }catch(IOException|RuntimeException ignored){/* Treat as a miss. */}
        }
        String raw=Documents.read(new FileInputStream(text),(original.isFile()?Documents.PDF_MAX:Documents.MAX)*4);
        Book book=build(c,id,raw,original);
        if(Thread.currentThread().isInterrupted())return book;
        FileOutputStream rawOut=null;
        try{
            rawOut=target.startWrite();
            DataOutputStream out=new DataOutputStream(new BufferedOutputStream(rawOut));
            out.writeInt(VERSION);out.writeUTF(stamp);out.writeUTF(book.signature);out.writeUTF(book.language);
            out.writeInt(book.lines.size());
            for(String line:book.lines)out.writeUTF(line);
            out.writeInt(book.chapters.size());
            for(Chapters.Entry entry:book.chapters){
                out.writeInt(entry.position);out.writeUTF(entry.title);out.writeInt(entry.level);
                out.writeBoolean(entry.bible);out.writeInt(entry.character);out.writeInt(entry.pdfPage);out.writeFloat(entry.pdfTop);
                out.writeBoolean(entry.book!=null);if(entry.book!=null)out.writeUTF(entry.book);
            }
            book.bible.write(out,book.lines);
            out.flush();target.finishWrite(rawOut);
        }catch(IOException|RuntimeException error){if(rawOut!=null)target.failWrite(rawOut);}
        return book;
    }

    static Book build(Context c,String id,String raw,File original){
        List<String> lines=Passages.split(raw);
        PdfPageMap pages=PdfPageMap.load(c,id,lines.size());
        Map<String,Integer> markup=Documents.headings(c,id);
        List<Chapters.Entry> chapters=Chapters.scan(raw,lines,markup,pages.total>0?pages::at:null);
        if(original!=null&&original.isFile()&&(chapters.isEmpty()||!chapters.get(0).bible)){
            List<Chapters.Entry> embedded=PdfOutline.read(c,original,lines,pages);
            if(!embedded.isEmpty())chapters=embedded;
        }
        if(original!=null&&original.isFile()){
            Map<String,PdfScanIndex.Heading> openings=PdfScanIndex.recoverBookOpenings(original,chapters,pages);
            if(!openings.isEmpty()){
                Map<Integer,String> observed=new HashMap<>();
                openings.forEach((key,heading)->observed.put(heading.page+1,key));
                chapters=Chapters.scan(raw,lines,markup,pages::at,observed);
            }
            chapters=PdfScanIndex.apply(c,id,chapters,pages);
            chapters=PdfScanIndex.addVerifiedOpenings(chapters,pages,openings);
        }
        String language=c.getSharedPreferences("state",0).getString("lang."+id,"");
        if(language.isEmpty()&&raw.length()>100&&!Narrator.SAMPLE.equals(id))language=BookLanguage.detect(raw);
        return new Book(lines,chapters,BibleVerses.analyze(raw,lines,chapters),Recording.key(id,"",1,lines),language,pages);
    }

    static int count(DataInputStream in,int max) throws IOException {
        int n=in.readInt();
        if(n<0||n>max)throw new IOException("Invalid reader cache count");
        return n;
    }
}

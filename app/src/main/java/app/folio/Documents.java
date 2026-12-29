package app.folio;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.text.Html;
import android.util.Xml;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.graphics.pdf.PdfRenderer;
import android.graphics.pdf.content.PdfPageTextContent;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.io.MemoryUsageSetting;
import com.tom_roush.pdfbox.text.PDFTextStripper;
import java.io.*;
import java.nio.charset.*;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.*;
import org.xmlpull.v1.XmlPullParser;

final class Documents {
    static final int MAX=16000000;
    private static final long IMPORT_RESERVE=32L*1024*1024;
    static String read(InputStream in,int limit) throws IOException {
        try(InputStream stream=in; ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[8192];
            for(int n;(n=stream.read(buf))!=-1;){
                if(out.size()+n>limit) throw new IOException("Document too large");
                out.write(buf,0,n);
            }
            byte[] b=out.toByteArray();
            boolean wide=b.length>=2 && ((b[0]==-1 && b[1]==-2)||(b[0]==-2 && b[1]==-1));
            String s=new String(b,wide?StandardCharsets.UTF_16:StandardCharsets.UTF_8);
            if(s.indexOf(0)>=0) throw new IOException("Unsupported binary document");
            return s.replace("\uFEFF","");
        }
    }
    static String error(String reason){
        if("Document too large".equals(reason))return Ui.s(R.string.ui_document_too_large);
        if("Unsupported binary document".equals(reason))return Ui.s(R.string.ui_unsupported_binary_document);
        return reason;
    }
    static String describe(Throwable e){
        String detail=e.getMessage();
        if(detail==null || detail.trim().isEmpty())detail=e.getClass().getSimpleName();
        detail=error(detail).replaceAll("\\s+"," ").trim();
        return detail.length()>240?detail.substring(0,240)+"…":detail;
    }
    static String save(Context c,String title,String text) throws IOException {
        return save(c,title,text,UUID.randomUUID().toString());
    }
    static String save(Context c,String title,String text,String id) throws IOException {
        text=text.trim();
        if(text.isEmpty()) throw new IOException(Ui.s(R.string.ui_no_readable_text_scanned_pages_need));
        if(text.length()>MAX) throw new IOException(Ui.s(R.string.ui_please_split_this_into_smaller_docum));
        File target=new File(c.getFilesDir(),id);
        if(target.isFile()&&c.getSharedPreferences("books",0).contains(id))return id;
        try{
            Files.write(target.toPath(),text.getBytes(StandardCharsets.UTF_8));
            if(!c.getSharedPreferences("books",0).edit().putString(id,title).commit())
                throw new IOException("Could not save book to library");
            if(Cast.hasDialogue(text))c.getSharedPreferences("state",0).edit().putBoolean("dialogueFound."+id,true).apply();
            return id;
        }catch(IOException | RuntimeException e){
            c.getSharedPreferences("books",0).edit().remove(id).apply();
            target.delete();
            throw e;
        }
    }
    interface Progress {void update(String name,int stage,String message,long done,long total);}
    static final Progress SILENT=(name,stage,message,done,total)->{};
    static String load(Context c,Uri uri) throws Exception {return load(c,uri,SILENT);}
    static String load(Context c,Uri uri,Progress progress) throws Exception {
        return load(c,uri,progress,null,null);
    }
    static String load(Context c,Uri uri,Progress progress,File job,String bookId) throws Exception {
        ContentResolver cr=c.getContentResolver();
        String name=Ui.s(R.string.ui_document);
        if(uri==null)throw new IOException("No document selected");
        long fileSize=-1;
        try(Cursor cur=cr.query(uri,new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE},null,null,null)){
            if(cur!=null && cur.moveToFirst()){if(!cur.isNull(0))name=cur.getString(0);if(!cur.isNull(1))fileSize=cur.getLong(1);}
        }catch(RuntimeException ignored){ /* Some providers do not expose display metadata. */ }
        if("file".equals(uri.getScheme())&&uri.getPath()!=null){File local=new File(uri.getPath());name=local.getName();fileSize=local.length();}
        progress.update(name,0,"Reading document…",0,fileSize);
        String ext=name.toLowerCase(Locale.ROOT),mime=null;
        try{mime=cr.getType(uri);}catch(RuntimeException ignored){}
        if(job!=null&&!job.isDirectory()&&!job.mkdirs())throw new IOException("Could not prepare import storage");
        File tmp=job==null?File.createTempFile("import",null,c.getCacheDir()):new File(job,"source");
        File volume=job==null?tmp:job;
        try {
            if(job==null||!tmp.isFile())try(InputStream in=cr.openInputStream(uri); OutputStream out=new FileOutputStream(job==null?tmp:new File(job,"source.part"))){
                if(in==null)throw new IOException("The selected file could not be opened. Download it to the device and try again.");
                byte[] buf=new byte[32768];
                long total=0,last=0;
                if(fileSize>volume.getUsableSpace()-IMPORT_RESERVE)
                    throw new IOException("Not enough free storage to import this document");
                long remaining=0;
                for(int n;(n=in.read(buf))!=-1;){
                    if(remaining<n)remaining=volume.getUsableSpace()-IMPORT_RESERVE;
                    if(remaining<n)throw new IOException("Not enough free storage to import this document");
                    out.write(buf,0,n);
                    total+=n;
                    remaining-=n;
                    // Refresh periodically in case another process is also using storage.
                    if(total/(4*1024*1024)!=(total-n)/(4*1024*1024))remaining=0;
                    if(total-last>=256*1024){last=total;progress.update(name,0,"Reading file · "+(total/1024)+" KB",total,fileSize);}
                }
            }
            if(job!=null&&!tmp.isFile()&&!new File(job,"source.part").renameTo(tmp))throw new IOException("Could not save import source");
            progress.update(name,1,"Extracting readable text…",0,0);
            String s;
            if(ext.endsWith(".pdf") || "application/pdf".equalsIgnoreCase(mime) || hasPdfHeader(tmp)){
                s=pdf(c,tmp,name,progress,job);
            } else if(ext.endsWith(".docx")||ext.endsWith(".odt")||ext.endsWith(".epub")){
                try(ZipFile z=new ZipFile(tmp)){
                    if(ext.endsWith(".epub")) s=epub(z);
                    else {
                        boolean word=ext.endsWith(".docx");
                        XmlPullParser p=xml(z,word?"word/document.xml":"content.xml");
                        StringBuilder result=new StringBuilder();
                        int depth=0;
                        for(int e;(e=p.next())!=1;){
                            String tag=p.getName();
                            if(e==2 && (word?"t":"p").equals(tag)) depth++;
                            if(e==4 && depth>0) result.append(p.getText());
                            if(e==3 && (word?"t":"p").equals(tag)) depth--;
                            if(e==3 && "p".equals(tag)) result.append("\n\n");
                            if(e==2 && ("tab".equals(tag)||"br".equals(tag))) result.append(" ");
                        }
                        s=result.toString();
                    }
                }
            } else {
                s=read(new FileInputStream(tmp),MAX*4);
                if(ext.matches(".*\\.html?")||"text/html".equals(mime)) s=html(s);
            }
            progress.update(name,2,"Saving text to your library…",0,0);
            String id=bookId==null?save(c,name.replaceFirst("\\.[^.]+$",""),s):save(c,name.replaceFirst("\\.[^.]+$",""),s,bookId);
            progress.update(name,2,"Preparing book cover…",0,0);
            ImportArt.extract(c,tmp,id,ext);
            if(ext.endsWith(".pdf")||"application/pdf".equalsIgnoreCase(mime)||hasPdfHeader(tmp)){
                try{if(job==null)Files.move(tmp.toPath(),new File(c.getFilesDir(),"original-"+id+".pdf").toPath(),java.nio.file.StandardCopyOption.ATOMIC_MOVE);
                    else Files.copy(tmp.toPath(),new File(c.getFilesDir(),"original-"+id+".pdf").toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);}
                catch(IOException error){android.util.Log.w("Folio","Original PDF not retained",error);}
            }
            return id;
        } finally { if(job==null)tmp.delete(); }
    }
    // Some Android document providers report generic MIME types or omit the extension.
    static boolean hasPdfHeader(File file) throws IOException {
        byte[] head=new byte[1024];
        try(InputStream in=new FileInputStream(file)){
            int n=0;
            while(n<head.length){
                int count=in.read(head,n,head.length-n);
                if(count<0)break;
                if(count==0)break;
                n+=count;
            }
            return new String(head,0,n,StandardCharsets.ISO_8859_1).contains("%PDF-");
        }
    }
    static String pdf(Context c,File file) throws Exception {return pdf(c,file,"PDF",SILENT);}
    static String pdf(Context c,File file,String name,Progress progress) throws Exception {
        return pdf(c,file,name,progress,null);
    }
    static String pdf(Context c,File file,String name,Progress progress,File job) throws Exception {
        PDFBoxResourceLoader.init(c);
        // Preserve access restrictions. Recovery is only allowed after PDFBox has
        // opened the file and confirmed that extracting its text is permitted.
        Exception first=null;
        try(PDDocument doc=PDDocument.load(file,MemoryUsageSetting.setupTempFileOnly().setTempDir(c.getCacheDir()))){
            if(!doc.getCurrentAccessPermission().canExtractContent())
                throw new IOException(Ui.s(R.string.ui_text_extraction_is_disabled_for_this));
            try(PdfOcr ocr=new PdfOcr(file)){
                String text=pdfBoxText(doc,name,progress,ocr,job);
                if(!text.trim().isEmpty())return text;
                first=new IOException("PDFBox found no readable text");
            }catch(java.util.concurrent.CancellationException error){throw error;}
            catch(PdfLimitException | PdfOcr.Failure error){throw error;}
            catch(IOException | RuntimeException e){first=e;}
            catch(StackOverflowError e){first=new IOException("PDF structure is too deeply nested",e);}
        }
        // Native Android PDF extraction uses a different engine and is offline.
        // Keep newer framework classes isolated from Android 8–14.
        if(Build.VERSION.SDK_INT>=35){
            try{
                progress.update(name,1,"Trying alternate PDF text extraction…",0,0);
                String recovered=NativePdf.text(file,name,progress,job);
                if(!recovered.trim().isEmpty())return recovered;
                throw new IOException("Android PDF engine found no readable text");
            }catch(java.util.concurrent.CancellationException stopped){throw stopped;}
            catch(PdfLimitException limit){throw limit;}
            catch(Exception | LinkageError e){
                throw new IOException("PDF import failed: "+describe(first)+"; recovery: "+describe(e),e);
            }
        }
        throw new IOException("PDF import failed: "+describe(first),first);
    }
    private static String pdfBoxText(PDDocument doc,String name,Progress progress,PdfOcr ocr,File job) throws IOException {
        StringBuilder result=new StringBuilder();
        int pages=doc.getNumberOfPages();
        for(int page=1;page<=pages;page++){
            progress.update(name,1,"Extracting page "+page+" / "+pages,page-1,pages);
            File checkpoint=job==null?null:new File(job,"pdfbox-"+page);
            if(checkpoint!=null&&checkpoint.isFile()){
                appendPdfPage(result,ImportCheckpoint.read(checkpoint));continue;
            }
            String text;
            try{text=pdfPage(doc,page,true);}
            catch(IOException | RuntimeException e){
                // Some font/layout errors only occur during position sorting.
                text=pdfPage(doc,page,false);
            }
            if(PdfOcr.needsRecognition(text)){
                progress.update(name,1,"Recognizing text on page "+page+" / "+pages,page-1,pages);
                text=ocr.supplement(page-1,text);
            }
            appendPdfPage(result,text);
            if(checkpoint!=null)ImportCheckpoint.write(checkpoint,text);
            if(page==1||page==pages||page%3==0)progress.update(name,1,"Extracting page "+page+" / "+pages,page,pages);
        }
        return normalizePdf(result.toString());
    }
    static String pdfPage(PDDocument doc,int page,boolean sorted) throws IOException {
        PDFTextStripper stripper=new PDFTextStripper();
        stripper.setSortByPosition(sorted);
        stripper.setParagraphEnd("\n\n");
        stripper.setStartPage(page);
        stripper.setEndPage(page);
        return stripper.getText(doc);
    }
    static class PdfLimitException extends IOException {
        PdfLimitException(){super(Ui.s(R.string.ui_please_split_this_pdf_into_smaller_f));}
    }
    static void appendPdfPage(StringBuilder result,String page) throws IOException {
        if(page==null || page.trim().isEmpty())return;
        if((long)result.length()+page.length()+2>MAX)throw new PdfLimitException();
        result.append(page).append("\n\n");
    }
    static String normalizePdf(String text){
        return text.replace("\u0000","").replace("\uFEFF","")
            .replaceAll("(?<=\\p{L})-\\r?\\n(?=\\p{Ll})","");
    }
    @android.annotation.TargetApi(35)
    static final class NativePdf {
        static String text(File file) throws IOException {return text(file,"PDF",SILENT);}
        static String text(File file,String name,Progress progress) throws IOException {
            return text(file,name,progress,null);
        }
        static String text(File file,String name,Progress progress,File job) throws IOException {
            StringBuilder result=new StringBuilder();
            ParcelFileDescriptor fd=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY);
            PdfRenderer renderer;
            try{renderer=new PdfRenderer(fd);}
            catch(IOException | RuntimeException | LinkageError e){fd.close();throw e;}
            try(PdfRenderer closeable=renderer; PdfOcr ocr=new PdfOcr(file)){
                for(int p=0;p<renderer.getPageCount();p++){
                    progress.update(name,1,"Extracting page "+(p+1)+" / "+renderer.getPageCount(),p,renderer.getPageCount());
                    File checkpoint=job==null?null:new File(job,"native-"+(p+1));
                    if(checkpoint!=null&&checkpoint.isFile()){
                        appendPdfPage(result,ImportCheckpoint.read(checkpoint));continue;
                    }
                    try(PdfRenderer.Page page=renderer.openPage(p)){
                        StringBuilder text=new StringBuilder();
                        for(PdfPageTextContent block:page.getTextContents()){
                            String value=block.getText();
                            if(value==null || value.isEmpty())continue;
                            if((long)result.length()+text.length()+value.length()+3>MAX)throw new PdfLimitException();
                            if(text.length()>0)text.append('\n');
                            text.append(value);
                        }
                        String extracted=text.toString();
                        if(PdfOcr.needsRecognition(extracted)){
                            progress.update(name,1,"Recognizing text on page "+(p+1)+" / "+renderer.getPageCount(),p,renderer.getPageCount());
                            extracted=ocr.supplement(page,extracted);
                        }
                        appendPdfPage(result,extracted);
                        if(checkpoint!=null)ImportCheckpoint.write(checkpoint,extracted);
                        int pages=renderer.getPageCount();if(p==0||p+1==pages||p%3==0)progress.update(name,1,"Extracting page "+(p+1)+" / "+pages,p+1,pages);
                    }
                }
            }
            return normalizePdf(result.toString());
        }
    }
    static String html(String s){
        return Html.fromHtml(s.replaceAll("(?is)<(head|script|style)\\b.*?</\\1>",""),0).toString();
    }
    static XmlPullParser xml(ZipFile z,String path) throws Exception {
        XmlPullParser p=Xml.newPullParser();
        p.setInput(new StringReader(read(z.getInputStream(z.getEntry(path)),MAX*4)));
        return p;
    }
    static String epub(ZipFile z) throws Exception {
        XmlPullParser p=xml(z,"META-INF/container.xml");
        String path=null;
        while(p.next()!=1) if("rootfile".equals(p.getName()) && p.getEventType()==2){
            path=p.getAttributeValue(null,"full-path"); break;
        }
        p=xml(z,path);
        Map<String,String> entries=new HashMap<>();
        StringBuilder s=new StringBuilder();
        int remaining=MAX*6;
        while(p.next()!=1) if(p.getEventType()==2){
            if("item".equals(p.getName())) entries.put(p.getAttributeValue(null,"id"),p.getAttributeValue(null,"href"));
            if("itemref".equals(p.getName())){
                String href=entries.get(p.getAttributeValue(null,"idref"));
                String file=new File(new File(path).getParent(),Uri.decode(href)).toPath().normalize().toString();
                String chapter=read(z.getInputStream(z.getEntry(file)),remaining);
                remaining-=chapter.length();
                s.append(html(chapter)).append("\n\n");
            }
        }
        return s.toString();
    }
}

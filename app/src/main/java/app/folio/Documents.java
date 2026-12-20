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
    static final int MAX=4000000;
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
        text=text.trim();
        if(text.isEmpty()) throw new IOException(Ui.s(R.string.ui_no_readable_text_scanned_pages_need));
        if(text.length()>MAX) throw new IOException(Ui.s(R.string.ui_please_split_this_into_smaller_docum));
        String id=UUID.randomUUID().toString();
        File target=new File(c.getFilesDir(),id);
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
    static String load(Context c,Uri uri) throws Exception {
        ContentResolver cr=c.getContentResolver();
        String name=Ui.s(R.string.ui_document);
        if(uri==null)throw new IOException("No document selected");
        try(Cursor cur=cr.query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(cur!=null && cur.moveToFirst() && !cur.isNull(0)) name=cur.getString(0);
        }catch(RuntimeException ignored){ /* Some providers do not expose display metadata. */ }
        String ext=name.toLowerCase(Locale.ROOT),mime=null;
        try{mime=cr.getType(uri);}catch(RuntimeException ignored){}
        File tmp=File.createTempFile("import",null,c.getCacheDir());
        try {
            try(InputStream in=cr.openInputStream(uri); OutputStream out=new FileOutputStream(tmp)){
                if(in==null)throw new IOException("The selected file could not be opened. Download it to the device and try again.");
                byte[] buf=new byte[32768];
                int total=0;
                for(int n;(n=in.read(buf))!=-1;){
                    if((total+=n)>100*1024*1024) throw new IOException(Ui.s(R.string.ui_maximum_file_size_is_100_mb));
                    out.write(buf,0,n);
                }
            }
            String s;
            if(ext.endsWith(".pdf") || "application/pdf".equalsIgnoreCase(mime) || hasPdfHeader(tmp)){
                s=pdf(c,tmp);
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
            String id=save(c,name.replaceFirst("\\.[^.]+$",""),s);
            ImportArt.extract(c,tmp,id,ext);
            if(ext.endsWith(".pdf")||"application/pdf".equalsIgnoreCase(mime)||hasPdfHeader(tmp)){
                try{Files.move(tmp.toPath(),new File(c.getFilesDir(),"original-"+id+".pdf").toPath(),java.nio.file.StandardCopyOption.ATOMIC_MOVE);}
                catch(IOException error){android.util.Log.w("Folio","Original PDF not retained",error);}
            }
            return id;
        } finally { tmp.delete(); }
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
    static String pdf(Context c,File file) throws Exception {
        PDFBoxResourceLoader.init(c);
        // Preserve access restrictions. Recovery is only allowed after PDFBox has
        // opened the file and confirmed that extracting its text is permitted.
        Exception first=null;
        try(PDDocument doc=PDDocument.load(file,MemoryUsageSetting.setupTempFileOnly().setTempDir(c.getCacheDir()))){
            if(!doc.getCurrentAccessPermission().canExtractContent())
                throw new IOException(Ui.s(R.string.ui_text_extraction_is_disabled_for_this));
            try{
                String text=pdfBoxText(doc);
                if(!text.trim().isEmpty())return text;
                first=new IOException("PDFBox found no readable text");
            }catch(PdfLimitException limit){throw limit;}
            catch(IOException | RuntimeException e){first=e;}
            catch(StackOverflowError e){first=new IOException("PDF structure is too deeply nested",e);}
        }
        // Native Android PDF extraction uses a different engine and is offline.
        // Keep newer framework classes isolated from Android 8–14.
        if(Build.VERSION.SDK_INT>=35){
            try{
                String recovered=NativePdf.text(file);
                if(!recovered.trim().isEmpty())return recovered;
                throw new IOException("Android PDF engine found no readable text");
            }catch(PdfLimitException limit){throw limit;}
            catch(Exception | LinkageError e){
                throw new IOException("PDF import failed: "+describe(first)+"; recovery: "+describe(e),e);
            }
        }
        throw new IOException("PDF import failed: "+describe(first),first);
    }
    static String pdfBoxText(PDDocument doc) throws IOException {
        StringBuilder result=new StringBuilder();
        int pages=doc.getNumberOfPages();
        for(int page=1;page<=pages;page++){
            String text;
            try{text=pdfPage(doc,page,true);}
            catch(IOException | RuntimeException e){
                // Some font/layout errors only occur during position sorting.
                text=pdfPage(doc,page,false);
            }
            appendPdfPage(result,text);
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
        static String text(File file) throws IOException {
            StringBuilder result=new StringBuilder();
            ParcelFileDescriptor fd=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY);
            PdfRenderer renderer;
            try{renderer=new PdfRenderer(fd);}
            catch(IOException | RuntimeException | LinkageError e){fd.close();throw e;}
            try(PdfRenderer closeable=renderer){
                for(int p=0;p<renderer.getPageCount();p++){
                    try(PdfRenderer.Page page=renderer.openPage(p)){
                        StringBuilder text=new StringBuilder();
                        for(PdfPageTextContent block:page.getTextContents()){
                            String value=block.getText();
                            if(value==null || value.isEmpty())continue;
                            if((long)result.length()+text.length()+value.length()+3>MAX)throw new PdfLimitException();
                            if(text.length()>0)text.append('\n');
                            text.append(value);
                        }
                        appendPdfPage(result,text.toString());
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

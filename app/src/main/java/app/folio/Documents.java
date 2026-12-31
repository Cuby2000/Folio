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
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem;
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineNode;
import com.tom_roush.pdfbox.io.MemoryUsageSetting;
import com.tom_roush.pdfbox.text.PDFTextStripper;
import java.io.*;
import java.nio.charset.*;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.*;
import org.xmlpull.v1.XmlPullParser;

final class Documents {
    static final int MAX=16_000_000, PDF_MAX=16_000_000;
    static final long MAX_OTHER_BYTES=100L<<20;
    private static final long RESERVE=32_000_000L;

    static void checkSize(long size,boolean pdf) throws IOException {
        if(!pdf&&size>MAX_OTHER_BYTES)throw new IOException(Ui.s(R.string.ui_maximum_file_size_is_100_mb));
    }

    static boolean fits(long bytes,long free){
        return free>=RESERVE&&bytes<=free-RESERVE;
    }

    static boolean copyImport(InputStream in,OutputStream out,long size,boolean pdf,String name,Progress progress) throws IOException {
        return copyImport(in,out,size,pdf,name,progress,()->Long.MAX_VALUE);
    }
    static boolean copyImport(InputStream in,OutputStream out,long size,boolean pdf,String name,Progress progress,
                              java.util.function.LongSupplier free) throws IOException {
        if(in==null)throw new IOException("The selected file could not be opened. Download it to the device and try again.");
        byte[] buffer=new byte[256*1024];
        int head=0;
        while(head<1024){
            int n=in.read(buffer,head,1024-head);
            if(n<0)break;
            head+=n;
        }
        pdf|=new String(buffer,0,head,StandardCharsets.ISO_8859_1).contains("%PDF-");
        checkSize(size,pdf);
        long available=free.getAsLong();
        if(!fits(Math.max(head,size),available))throw new IOException("Not enough free storage");
        out.write(buffer,0,head);
        long total=head,last=0,checked=0;
        for(int n;(n=in.read(buffer))!=-1;){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            if(total-checked>=8L*1024*1024){
                available=free.getAsLong();checked=total;
            }
            if(!fits(total-checked+n,available))throw new IOException("Not enough free storage");
            total+=n;
            checkSize(total,pdf);
            out.write(buffer,0,n);
            if(total-last>=4L*1024*1024){
                last=total;
                progress.update(name,0,"Reading file · "+(total/1048576)+" MB",total,size);
            }
        }
        return pdf;
    }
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
    static void clearReadCache(Context c,String id){
        BookReadCache.clear(c,id);
        PdfScanIndex.clear(c,id);
        c.getSharedPreferences("state",0).edit().remove("pdfCoverage."+id).remove("pdfReview."+id).apply();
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
        return save(c,title,text,UUID.randomUUID().toString(),MAX);
    }
    static String save(Context c,String title,String text,String id) throws IOException {
        return save(c,title,text,id,MAX);
    }
    private static String save(Context c,String title,String text,int limit) throws IOException {
        return save(c,title,text,UUID.randomUUID().toString(),limit);
    }
    private static String save(Context c,String title,String text,String id,int limit) throws IOException {
        text=text.trim();
        if(text.isEmpty())throw new IOException(Ui.s(R.string.ui_no_readable_text_scanned_pages_need));
        if(text.length()>limit)throw new IOException(Ui.s(R.string.ui_please_split_this_into_smaller_docum));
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
    static final class PdfImportOptions {
        final boolean detailed,images,columns;

        PdfImportOptions(SharedPreferences preferences){
            detailed=preferences.getBoolean(PdfOcr.DETAILED_KEY,false);
            images=detailed||preferences.getBoolean(PdfOcr.KEY,true);
            columns=detailed||preferences.getBoolean(PdfColumns.KEY,false);
        }
    }

    interface Progress {void update(String name,int stage,String message,long done,long total);}
    static final Progress SILENT=(name,stage,message,done,total)->{};
    static String load(Context c,Uri uri) throws Exception {return load(c,uri,SILENT);}
    static String load(Context c,Uri uri,Progress progress) throws Exception {return load(c,uri,progress,null,null);}
    static String load(Context c,Uri uri,Progress progress,File job,String bookId) throws Exception {
        PdfImportOptions options=new PdfImportOptions(Ui.prefs());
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
        boolean isPdf;
        try {
            if(job==null||!tmp.isFile()){
                if(!fits(fileSize,volume.getUsableSpace()))throw new IOException("Not enough free storage");
                File staging=job==null?tmp:new File(job,"source.part");
                try(InputStream in=cr.openInputStream(uri); OutputStream out=new FileOutputStream(staging)){
                    isPdf=copyImport(in,out,fileSize,ext.endsWith(".pdf")||"application/pdf".equalsIgnoreCase(mime),name,progress,volume::getUsableSpace);
                }
                if(job!=null&&!staging.renameTo(tmp))throw new IOException("Could not save import source");
            }else isPdf=ext.endsWith(".pdf")||"application/pdf".equalsIgnoreCase(mime)||hasPdfHeader(tmp);
            progress.update(name,1,"Extracting readable text…",0,0);
            Map<String,Integer> headings=new LinkedHashMap<>();
            PdfPageMap.Builder pages=isPdf?new PdfPageMap.Builder():null;
            String s;
            if(isPdf){
                try{s=pdf(c,tmp,name,progress,headings,options.columns,pages,options.images,options.detailed?"":null,job);}
                catch(PdfLimitException large){
                    // Never discard the original because the in-memory narration is full.
                    String note=Reader.tr("Narration limit reached. Open Original PDF in Tools for the remaining pages.",
                        "Límite de narración alcanzado. Abre PDF original en Herramientas para ver el resto.",
                        "Limita de lectură a fost atinsă. Deschide PDF original din Instrumente pentru restul paginilor.",
                        "Limite de lecture atteinte. Ouvrez PDF original dans Outils pour les pages suivantes.");
                    s=large.prefix+"\n\n"+note;
                    pages.finishPartial(note);
                    Ui.notifyUser(note);
                }
            } else if(ext.endsWith(".docx")||ext.endsWith(".odt")||ext.endsWith(".epub")){
                try(ZipFile z=new ZipFile(tmp)){
                    if(ext.endsWith(".epub")) s=epub(z,headings);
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
                if(ext.matches(".*\\.html?")||"text/html".equals(mime)) s=html(s,headings);
            }
            progress.update(name,2,"Saving text to your library…",0,0);
            String id=save(c,name.replaceFirst("\\.[^.]+$",""),s,bookId==null?UUID.randomUUID().toString():bookId,isPdf?PDF_MAX:MAX);
            if(!headings.isEmpty()){
                try(DataOutputStream data=new DataOutputStream(c.openFileOutput("outline-"+id,0))){
                    for(Map.Entry<String,Integer> e:headings.entrySet()){
                        data.writeByte(e.getValue());data.writeUTF(e.getKey());
                    }
                }catch(IOException ignored){c.deleteFile("outline-"+id);}
            }
            progress.update(name,2,"Preparing book cover…",0,0);
            ImportArt.extract(c,tmp,id,ext);
            if(isPdf){
                pages.save(c,id);
                try{if(job==null)Files.move(tmp.toPath(),new File(c.getFilesDir(),"original-"+id+".pdf").toPath(),java.nio.file.StandardCopyOption.ATOMIC_MOVE);
                    else Files.copy(tmp.toPath(),new File(c.getFilesDir(),"original-"+id+".pdf").toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);}
                catch(IOException error){
                    // This import is incomplete. Only roll back the newly generated UUID.
                    c.getSharedPreferences("books",0).edit().remove(id).apply();
                    c.deleteFile(id);c.deleteFile("outline-"+id);c.deleteFile("pdfpages-"+id);c.deleteFile("cover-"+id+".jpg");
                    throw new IOException("Could not save original PDF",error);
                }
            }
            return id;
        } finally { if(job==null)tmp.delete(); }
    }
    static String rescan(Context c,String source,String name,Progress progress) throws Exception {
        File original=new File(c.getFilesDir(),"original-"+source+".pdf");
        Map<String,Integer> headings=new LinkedHashMap<>();
        PdfPageMap.Builder pages=new PdfPageMap.Builder();
        String text;
        String language=c.getSharedPreferences("state",0).getString("lang."+source,"");
        try{text=pdf(c,original,name,progress,headings,true,pages,true,language);}
        catch(PdfLimitException large){
            String note=Reader.tr("Open Original PDF for the remaining pages.",
                "Abre PDF original para ver el resto.","Deschide PDF original pentru paginile rămase.",
                "Ouvrez le PDF original pour les pages suivantes.");
            text=large.prefix+"\n\n"+note;
            pages.finishPartial(note);
        }
        progress.update(name,2,"Saving repaired copy…",0,0);
        String id=save(c,name,text,PDF_MAX);
        File saved=new File(c.getFilesDir(),"original-"+id+".pdf");
        try{
            // Both entries refer to the same immutable PDF on disk. Deleting
            // either library entry leaves the other link intact.
            try{Files.createLink(saved.toPath(),original.toPath());}
            catch(IOException|UnsupportedOperationException error){
                if(!fits(original.length(),c.getFilesDir().getUsableSpace()))throw new IOException("Not enough free storage",error);
                Files.copy(original.toPath(),saved.toPath());
            }
        }catch(IOException|RuntimeException error){
            saved.delete();
            c.deleteFile(id);
            c.getSharedPreferences("books",0).edit().remove(id).apply();
            throw error;
        }
        if(!headings.isEmpty()){
            try(DataOutputStream data=new DataOutputStream(c.openFileOutput("outline-"+id,0))){
                for(Map.Entry<String,Integer> entry:headings.entrySet()){
                    data.writeByte(entry.getValue());
                    data.writeUTF(entry.getKey());
                }
            }catch(IOException ignored){c.deleteFile("outline-"+id);}
        }
        pages.save(c,id);
        File cover=new File(c.getFilesDir(),"cover-"+source+".jpg");
        if(cover.isFile()){
            try{Files.copy(cover.toPath(),new File(c.getFilesDir(),"cover-"+id+".jpg").toPath());}
            catch(IOException ignored){}
        }
        return id;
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
    // Match bookmark titles to the extracted text, never assume a PDF page number
    // is a sentence number. Malformed or cyclic bookmark trees are optional.
    static void bookmarks(PDOutlineNode node,int level,Map<String,Integer> headings,Set<Object> seen){
        if(node==null||level>6)return;
        for(PDOutlineItem item=node.getFirstChild();item!=null;item=item.getNextSibling()){
            if(seen.size()>=10000||!seen.add(item.getCOSObject()))return;
            String title=item.getTitle();
            if(title!=null&&title.length()<=170)headings.put(title.trim(),level);
            bookmarks(item,level+1,headings,seen);
        }
    }
    static String pdf(Context c,File file,String name,Progress progress,Map<String,Integer> headings) throws Exception {
        return pdf(c,file,name,progress,headings,headings!=null&&Ui.prefs().getBoolean(PdfColumns.KEY,false),null);
    }
    static String pdf(Context c,File file,String name,Progress progress,Map<String,Integer> headings,boolean columns,PdfPageMap.Builder mapping) throws Exception {
        return pdf(c,file,name,progress,headings,columns,mapping,Ui.prefs().getBoolean(PdfOcr.KEY,true),null);
    }

    private static String pdf(Context c,File file,String name,Progress progress,Map<String,Integer> headings,
                              boolean columns,PdfPageMap.Builder mapping,boolean scanImages,String detailedLanguage) throws Exception {
        return pdf(c,file,name,progress,headings,columns,mapping,scanImages,detailedLanguage,null);
    }
    private static String pdf(Context c,File file,String name,Progress progress,Map<String,Integer> headings,
                              boolean columns,PdfPageMap.Builder mapping,boolean scanImages,String detailedLanguage,File job) throws Exception {
        PDFBoxResourceLoader.init(c);
        // Preserve access restrictions. Recovery is only allowed after PDFBox has
        // opened the file and confirmed that extracting its text is permitted.
        Exception first=null;
        try(PDDocument doc=PDDocument.load(file,MemoryUsageSetting.setupTempFileOnly().setTempDir(c.getCacheDir()))){
            if(!doc.getCurrentAccessPermission().canExtractContent())
                throw new IOException(Ui.s(R.string.ui_text_extraction_is_disabled_for_this));
            if(headings!=null){
                try{bookmarks(doc.getDocumentCatalog().getDocumentOutline(),1,headings,new HashSet<>());}
                catch(RuntimeException ignored){headings.clear();}
            }
            try{
                String text;
                try(PdfOcr ocr=scanImages||columns?
                    new PdfOcr(file,columns,detailedLanguage==null?null:c,detailedLanguage==null?"":detailedLanguage):null){
                    text=PdfPages.read(doc,name,progress,ocr,columns,mapping,job);
                }
                if(!text.trim().isEmpty())return text;
                if(headings!=null&&doc.getNumberOfPages()>0){
                    // Try the native extractor before falling back to viewing scanned pages.
                    first=new NoPdfText();
                }else first=new IOException(scanImages?Reader.tr("No readable text found, including in images.",
                    "No se encontró texto legible, ni en las imágenes.","Nu s-a găsit text lizibil nici în imagini.",
                    "Aucun texte lisible trouvé, même dans les images."):
                    Reader.tr("No readable text. Enable Read text in PDF images in + Add and try again.",
                    "Sin texto legible. Activa Leer texto de imágenes en PDF en + Añadir y vuelve a intentarlo.",
                    "Nu există text lizibil. Activează Citește textul din imaginile PDF în + Adaugă și reîncearcă.",
                    "Aucun texte lisible. Activez Lire le texte des images PDF dans + Ajouter et réessayez."));
            }catch(PdfLimitException | InterruptedIOException | PdfOcr.Failure limit){throw limit;}
            catch(java.util.concurrent.CancellationException stopped){throw stopped;}
            catch(IOException | RuntimeException e){first=e;}
            catch(StackOverflowError e){first=new IOException("PDF structure is too deeply nested",e);}
        }
        // Native Android PDF extraction uses a different engine and is offline.
        // Keep newer framework classes isolated from Android 8–14.
        if(Build.VERSION.SDK_INT>=35){
            try{
                progress.update(name,1,"Trying alternate PDF text extraction…",0,0);
                String recovered=NativePdf.text(file,name,progress,mapping,scanImages,job);
                if(!recovered.trim().isEmpty())return recovered;
                throw new IOException("Android PDF engine found no readable text");
            }catch(PdfLimitException | InterruptedIOException | PdfOcr.Failure limit){throw limit;}
            catch(java.util.concurrent.CancellationException stopped){throw stopped;}
            catch(Exception | LinkageError e){
                if(first instanceof NoPdfText)return originalOnly();
                throw new IOException("PDF import failed: "+describe(first)+"; recovery: "+describe(e),e);
            }
        }
        if(first instanceof NoPdfText)return originalOnly();
        throw new IOException("PDF import failed: "+describe(first),first);
    }
    static String pdfBoxText(PDDocument doc) throws IOException {return pdfBoxText(doc,"PDF",SILENT);}
    static String pdfBoxText(PDDocument doc,String name,Progress progress) throws IOException {
        return PdfPages.read(doc,name,progress,null);
    }
    static String pdfPage(PDDocument doc,int page,boolean sorted) throws IOException {
        PDFTextStripper stripper=new PDFTextStripper();
        stripper.setSortByPosition(sorted);
        stripper.setParagraphEnd("\n\n");
        stripper.setStartPage(page);
        stripper.setEndPage(page);
        return stripper.getText(doc);
    }
    private static class NoPdfText extends IOException {}
    private static String originalOnly(){
        return Reader.tr("Open Original PDF in Tools to view these pages and select text. To narrate a scan, enable Read text in PDF images before importing.",
            "Abre PDF original en Herramientas para ver páginas y seleccionar texto. Para narrar, activa Leer texto de imágenes en PDF antes de importar.",
            "Deschide PDF original din Instrumente pentru a selecta text. Pentru lectură, activează recunoașterea textului înainte de import.",
            "Ouvrez PDF original dans Outils pour sélectionner du texte. Pour la lecture, activez la reconnaissance de texte avant l’import.");
    }
    static class PdfLimitException extends IOException {
        final String prefix;
        PdfLimitException(StringBuilder text){
            super(Ui.s(R.string.ui_please_split_this_pdf_into_smaller_f));
            int end=text.length();
            if(end>0&&Character.isHighSurrogate(text.charAt(end-1)))end--;
            prefix=normalizePdf(text.substring(0,end));
        }
    }
    static void appendPdfPage(StringBuilder result,String page) throws IOException {
        if(page==null || page.trim().isEmpty())return;
        if((long)result.length()+page.length()+2>PDF_MAX-512)throw new PdfLimitException(result);
        result.append(page).append("\n\n");
    }
    static String normalizePdf(String text){
        return text.replace("\u0000","").replace("\uFEFF","")
            .replaceAll("(?<=\\p{L})-\\r?\\n(?=\\p{Ll})","");
    }
    @android.annotation.TargetApi(35)
    static final class NativePdf {
        static String text(File file) throws IOException {return text(file,"PDF",SILENT,null,false,null);}
        static String text(File file,String name,Progress progress) throws IOException {return text(file,name,progress,null,false,null);}
        static String text(File file,String name,Progress progress,PdfPageMap.Builder mapping,boolean scanImages,File job) throws IOException {
            StringBuilder result=new StringBuilder();
            ParcelFileDescriptor fd=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY);
            PdfRenderer renderer;
            try{renderer=new PdfRenderer(fd);}
            catch(IOException | RuntimeException | LinkageError e){fd.close();throw e;}
            try(PdfRenderer closeable=renderer;PdfOcr ocr=scanImages?new PdfOcr(file):null){
                if(mapping!=null)mapping.reset(renderer.getPageCount());
                for(int p=0;p<renderer.getPageCount();p++){
                    progress.update(name,1,"Extracting page "+(p+1)+" / "+renderer.getPageCount(),p,renderer.getPageCount());
                    File checkpoint=job==null?null:new File(job,"native-"+(p+1));
                    if(checkpoint!=null&&checkpoint.isFile()){
                        String extracted=ImportCheckpoint.read(checkpoint);
                        appendPdfPage(result,extracted);
                        if(mapping!=null)mapping.add(p+1,extracted);
                        continue;
                    }
                    try(PdfRenderer.Page page=renderer.openPage(p)){
                        StringBuilder text=new StringBuilder();
                        for(PdfPageTextContent block:page.getTextContents()){
                            String value=block.getText();
                            if(value==null || value.isEmpty())continue;
                            if((long)result.length()+text.length()+value.length()+3>PDF_MAX-512)throw new PdfLimitException(result);
                            if(text.length()>0)text.append('\n');
                            text.append(value);
                        }
                        String extracted=text.toString();
                        if(ocr!=null&&extracted.codePoints().filter(Character::isLetter).limit(24).count()<24)
                            extracted=PdfPages.merge(extracted,ocr.lines(p));
                        appendPdfPage(result,extracted);
                        if(mapping!=null)mapping.add(p+1,extracted);
                        if(checkpoint!=null)ImportCheckpoint.write(checkpoint,extracted);
                        int pages=renderer.getPageCount();if(p==0||p+1==pages||p%3==0)progress.update(name,1,"Extracting page "+(p+1)+" / "+pages,p+1,pages);
                    }
                }
            }
            return normalizePdf(result.toString());
        }
    }
    static Map<String,Integer> headings(Context c,String id){
        Map<String,Integer> levels=new HashMap<>();
        try(DataInputStream data=new DataInputStream(c.openFileInput("outline-"+id))){
            for(int depth;(depth=data.read())!=-1;)levels.put(data.readUTF(),depth);
        }catch(IOException ignored){levels.clear();}
        return levels;
    }
    static String html(String s,Map<String,Integer> headings){
        // Preserve the existing Android text extraction and sentence offsets.
        if(headings!=null&&s.length()<=MAX){
            org.jsoup.nodes.Document doc=org.jsoup.Jsoup.parse(s);
            doc.select("nav,script,style").remove();
            for(org.jsoup.nodes.Element h:doc.select("h1,h2,h3,h4,h5,h6")){
                if(headings.size()>=10000)break;
                String title=h.text();
                if(!title.isEmpty()&&title.length()<=170)headings.put(title,h.tagName().charAt(1)-'0');
            }
        }
        return html(s);
    }
    static String html(String s){
        return Html.fromHtml(s.replaceAll("(?is)<(head|script|style)\\b.*?</\\1>",""),0).toString();
    }
    static XmlPullParser xml(ZipFile z,String path) throws Exception {
        XmlPullParser p=Xml.newPullParser();
        p.setInput(new StringReader(read(z.getInputStream(z.getEntry(path)),MAX*4)));
        return p;
    }
    static String epub(ZipFile z) throws Exception {return epub(z,null);}
    static String epub(ZipFile z,Map<String,Integer> headings) throws Exception {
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
                s.append(html(chapter,headings)).append("\n\n");
            }
        }
        return s.toString();
    }
}

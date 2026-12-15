package app.folio;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.text.Html;
import android.util.Xml;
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
    static String save(Context c,String title,String text) throws IOException {
        text=text.trim();
        if(text.isEmpty()) throw new IOException(Ui.s(R.string.ui_no_readable_text_scanned_pages_need));
        if(text.length()>MAX) throw new IOException(Ui.s(R.string.ui_please_split_this_into_smaller_docum));
        String id=UUID.randomUUID().toString();
        File dest=new File(c.getFilesDir(),id),temp=File.createTempFile("book-",".tmp",c.getFilesDir());
        try{
            try(FileOutputStream out=new FileOutputStream(temp)){out.write(text.getBytes(StandardCharsets.UTF_8));out.getFD().sync();}
            Files.move(temp.toPath(),dest.toPath(),java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            if(!c.getSharedPreferences("books",0).edit().putString(id,title).commit()){dest.delete();throw new IOException("Could not save book");}
            String language=Cast.detectLanguage(text);
            android.content.SharedPreferences.Editor state=c.getSharedPreferences("state",0).edit();
            if(!language.isEmpty())state.putString("lang."+id,language);
            if(Cast.hasDialogue(text))state.putBoolean("dialogueFound."+id,true);
            state.apply();
        }finally{temp.delete();}
        return id;
    }
    static String load(Context c,Uri uri) throws Exception {
        ContentResolver cr=c.getContentResolver();
        String name=Ui.s(R.string.ui_document);
        if("file".equals(uri.getScheme()))name=new File(uri.getPath()).getName();
        else try(Cursor cur=cr.query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(cur!=null && cur.moveToFirst() && !cur.isNull(0)) name=cur.getString(0);
        }
        String ext=name.toLowerCase(Locale.ROOT),mime="file".equals(uri.getScheme())?null:cr.getType(uri);
        File tmp=File.createTempFile("import",null,c.getCacheDir());
        try {
            try(InputStream in=cr.openInputStream(uri); OutputStream out=new FileOutputStream(tmp)){
                byte[] buf=new byte[32768];
                int total=0;
                for(int n;(n=in.read(buf))!=-1;){
                    if((total+=n)>100*1024*1024) throw new IOException(Ui.s(R.string.ui_maximum_file_size_is_100_mb));
                    out.write(buf,0,n);
                }
            }
            String s;
            if(ext.endsWith(".pdf") || "application/pdf".equals(mime)){
                PDFBoxResourceLoader.init(c);
                try(PDDocument doc=PDDocument.load(tmp,MemoryUsageSetting.setupMixed(16000000).setTempDir(c.getCacheDir()))){
                    if(!doc.getCurrentAccessPermission().canExtractContent()) throw new IOException(Ui.s(R.string.ui_text_extraction_is_disabled_for_this));
                    PDFTextStripper stripper=new PDFTextStripper();
                    stripper.setSortByPosition(true);
                    stripper.setParagraphEnd("\n\n");
                    StringBuilder result=new StringBuilder();
                    for(int i=1;i<=doc.getNumberOfPages();i+=25){
                        stripper.setStartPage(i);
                        stripper.setEndPage(i+24);
                        result.append(stripper.getText(doc)).append("\n\n");
                        if(result.length()>MAX) throw new IOException(Ui.s(R.string.ui_please_split_this_pdf_into_smaller_f));
                    }
                    s=result.toString().replaceAll("(?<=\\p{L})-\\r?\\n(?=\\p{Ll})","");
                }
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
            if(ext.endsWith(".pdf")||"application/pdf".equals(mime)){
                try{Files.move(tmp.toPath(),new File(c.getFilesDir(),"original-"+id+".pdf").toPath(),java.nio.file.StandardCopyOption.ATOMIC_MOVE);}
                catch(IOException error){android.util.Log.w("Folio","Original PDF not retained",error);}
            }
            return id;
        } finally { tmp.delete(); }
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

package app.folio;

import android.content.Context;
import android.util.Xml;
import org.xmlpull.v1.XmlPullParser;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;

/** Individual preprints from the official arXiv API; no bulk downloads or redistribution. */
final class ArxivCatalog {
    static long lastRequest;
    static synchronized String query(String url)throws Exception{
        long wait=3000-(android.os.SystemClock.elapsedRealtime()-lastRequest);if(lastRequest!=0&&wait>0)Thread.sleep(wait);
        try{return BookSource.get(url,3000000,20000);}finally{lastRequest=android.os.SystemClock.elapsedRealtime();}
    }
    static boolean validId(String id){return id.matches("(?:[0-9]{4}\\.[0-9]{4,5}|[a-zA-Z.-]+/[0-9]{7})(?:v[0-9]+)?");}
    static OnlineCatalog.Page search(String q,String cursor)throws Exception{
        int start=cursor.isEmpty()?0:Integer.parseInt(cursor);
        String expression=q.isEmpty()?"all:*":"all:"+q;
        String raw=query("https://export.arxiv.org/api/query?search_query="+BookSource.encode(expression)+"&start="+start+"&max_results=25");
        XmlPullParser p=Xml.newPullParser();p.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false);p.setInput(new StringReader(raw));
        List<BookSource> books=new ArrayList<>();int total=0,count=0,entry=-1;String title="",id="";List<String> authors=new ArrayList<>();
        for(int e=p.getEventType();e!=XmlPullParser.END_DOCUMENT;e=p.next()){
            if(e==XmlPullParser.START_TAG){
                String name=p.getName();
                if("entry".equals(name)){entry=p.getDepth();title="";id="";authors.clear();count++;}
                else if(entry<0&&"totalResults".equals(name)){try{total=Integer.parseInt(p.nextText().trim());}catch(NumberFormatException ignored){}}
                else if(entry>=0&&"title".equals(name)&&p.getDepth()==entry+1)title=p.nextText().replaceAll("\\s+"," ").trim();
                else if(entry>=0&&"name".equals(name)&&p.getDepth()==entry+2)authors.add(p.nextText().trim());
                else if(entry>=0&&"id".equals(name)){String url=p.nextText();try{URL u=new URL(url);if("arxiv.org".equals(u.getHost())&&u.getPath().startsWith("/abs/"))id=u.getPath().substring(5);}catch(Exception ignored){}}
            }else if(e==XmlPullParser.END_TAG&&p.getDepth()==entry){
                if(validId(id)&&!title.isEmpty())books.add(new BookSource("arxiv:"+id,title,String.join(", ",authors),""));entry=-1;
            }
        }
        return new OnlineCatalog.Page(books,count>0&&start+count<total?Integer.toString(start+count):"");
    }
    static String save(Context c,BookSource b)throws Exception{
        String id=b.id.substring(6);if(!validId(id))throw new IOException("Invalid arXiv identifier");
        File pdf=File.createTempFile("arxiv-",".pdf",c.getCacheDir());
        try{
            HttpURLConnection connection=BookSource.open("https://arxiv.org/pdf/"+id,30000);
            try(InputStream in=connection.getInputStream();OutputStream out=new FileOutputStream(pdf)){
                String host=connection.getURL().getHost();if(!"arxiv.org".equals(host)&&!"export.arxiv.org".equals(host))throw new IOException("Unexpected PDF host");
                Documents.copyImport(in,out,connection.getContentLengthLong(),true,b.title,Documents.SILENT);
            }finally{connection.disconnect();}
            String body=Documents.pdf(c,pdf);
            if(body.trim().length()<100)throw new IOException("No readable PDF text");
            String text=b.title+"\n"+b.author+"\nhttps://arxiv.org/abs/"+id+"\n\n"+body;
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            String saved=Documents.save(c,b.title,text);
            try{Files.move(pdf.toPath(),new File(c.getFilesDir(),"original-"+saved+".pdf").toPath(),StandardCopyOption.ATOMIC_MOVE);}
            catch(IOException error){android.util.Log.w("Folio","Original PDF not retained",error);}
            return saved;
        }finally{pdf.delete();}
    }
}

package app.folio;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.zip.ZipFile;
import org.xmlpull.v1.XmlPullParser;
import android.util.Xml;

/** Individual authorized public releases, not the subscriber-only complete feed. */
final class StandardCatalog {
    static final String BASE="https://standardebooks.org";
    static boolean validPath(String path){return path.matches("/ebooks/[a-z0-9-]+/[a-z0-9-]+(?:/[a-z0-9-]+)?");}
    static OnlineCatalog.Page releases(String query)throws Exception{
        String raw=BookSource.get(BASE+"/feeds/atom/new-releases",3000000,15000);
        XmlPullParser p=Xml.newPullParser();p.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false);p.setInput(new StringReader(raw));
        List<BookSource> books=new ArrayList<>();String title="",author="",path="";int entry=-1;
        for(int e=p.getEventType();e!=XmlPullParser.END_DOCUMENT;e=p.next()){
            if(e==XmlPullParser.START_TAG){
                String name=p.getName();if("entry".equals(name)){entry=p.getDepth();title="";author="";path="";}
                else if(entry>=0&&"title".equals(name)&&p.getDepth()==entry+1)title=p.nextText();
                else if(entry>=0&&"name".equals(name)&&p.getDepth()==entry+2)author=p.nextText();
                else if(entry>=0&&"link".equals(name)){String href=p.getAttributeValue(null,"href");if(href!=null)try{URL url=new URL(new URL(BASE),href);if("https".equals(url.getProtocol())&&"standardebooks.org".equals(url.getHost())&&validPath(url.getPath()))path=url.getPath();}catch(Exception ignored){}}
                else if(entry>=0&&"id".equals(name)){String id=p.nextText();try{URL url=new URL(id);if("standardebooks.org".equals(url.getHost())&&validPath(url.getPath()))path=url.getPath();}catch(Exception ignored){}}
            }else if(e==XmlPullParser.END_TAG&&p.getDepth()==entry){
                if(validPath(path)&&!title.isEmpty()&&BookSource.norm(title+" "+author).contains(BookSource.norm(query)))books.add(new BookSource("se:"+path,title,author,"en"));
                entry=-1;
            }
        }
        return new OnlineCatalog.Page(books,"");
    }
    static String text(BookSource b,File cache)throws Exception{
        String path=b.id.substring(3);if(!validPath(path))throw new IOException("Invalid Standard Ebooks edition");
        String html=BookSource.get(BASE+path,2000000,15000);
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("href=[\"']([^\"']+)[\"']",java.util.regex.Pattern.CASE_INSENSITIVE).matcher(html);
        URL download=null;
        while(m.find()){
            URL url;try{url=new URL(new URL(BASE+path),m.group(1).replace("&amp;","&"));}catch(Exception ignored){continue;}
            String p=url.getPath();if("https".equals(url.getProtocol())&&"standardebooks.org".equals(url.getHost())&&p.startsWith(path+"/downloads/")&&p.endsWith(".epub")&&!p.endsWith(".kepub.epub")&&!p.endsWith("_advanced.epub")){download=url;break;}
        }
        if(download==null)throw new IOException("No publicly available EPUB link for this edition");
        File file=File.createTempFile("standard-",".epub",cache);
        try{
            HttpURLConnection c=BookSource.open(download.toString(),25000);
            try(InputStream in=c.getInputStream();OutputStream out=new FileOutputStream(file)){
                if(!"standardebooks.org".equals(c.getURL().getHost()))throw new IOException("Unexpected download host");
                int total=0;byte[] bytes=new byte[16384];for(int n;(n=in.read(bytes))!=-1;){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();if((total+=n)>20000000)throw new IOException("EPUB exceeds 20 MB");out.write(bytes,0,n);}
            }finally{c.disconnect();}
            try(ZipFile z=new ZipFile(file)){String text=Documents.epub(z).trim();if(text.length()<100||text.length()>Documents.MAX)throw new IOException("Unsupported or oversized ebook");return text;}
        }finally{file.delete();}
    }
}

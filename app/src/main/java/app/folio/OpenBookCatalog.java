package app.folio;

import android.content.Context;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.io.MemoryUsageSetting;
import com.tom_roush.pdfbox.text.PDFTextStripper;

/** Official open-access metadata exports; resolve only explicitly public acquisitions. */
final class OpenBookCatalog {
    static final Map<Integer,List<BookSource>> indexes=new HashMap<>();
    static synchronized List<BookSource> index(Context c,int provider)throws IOException{
        if(indexes.containsKey(provider))return indexes.get(provider);
        List<BookSource> out=new ArrayList<>();
        try(BufferedReader in=new BufferedReader(new InputStreamReader(new GZIPInputStream(c.getAssets().open("books/"+(provider==8?"oapen":"doab")+".tsv.gz")),StandardCharsets.UTF_8))){
            for(String line;(line=in.readLine())!=null;){
                String[] row=line.split("\t",-1);if(row.length!=3||!allowedAcademic(row[2])||row[0].isEmpty())continue;
                String id=(provider==8?"oa:":"doab:")+android.util.Base64.encodeToString(row[2].getBytes(StandardCharsets.UTF_8),android.util.Base64.URL_SAFE|android.util.Base64.NO_WRAP|android.util.Base64.NO_PADDING);
                out.add(new BookSource(id,row[0],row[1],""));
            }
        }
        indexes.put(provider,out);return out;
    }
    static OnlineCatalog.Page search(Context c,int provider,String query,String cursor)throws IOException{
        List<BookSource> matches=new ArrayList<>();
        String q=BookSource.norm(query.trim());
        for(BookSource b:index(c,provider)){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            String hay=BookSource.norm(b.title+" "+b.author);boolean match=true;
            for(String w:q.split("\\s+"))if(!hay.contains(w)){match=false;break;}
            if(match)matches.add(b);
        }
        return CatalogCache.page(matches,cursor);
    }
    static boolean allowedAcademic(String value){
        try{
            URL u=new URL(value);String h=u.getHost().toLowerCase(Locale.ROOT),p=u.getPath().toLowerCase(Locale.ROOT);
            if(!"https".equals(u.getProtocol())||u.getUserInfo()!=null||u.getPort()!=-1)return false;
            if(h.equals("library.oapen.org")||h.equals("admin.library.oapen.org"))return p.startsWith("/handle/")||p.startsWith("/bitstream/")||p.startsWith("/server/api/core/bitstreams/");
            if(h.equals("hdl.handle.net"))return p.matches("/20\\.500\\.12657/[0-9]+/?");
            return (h.equals("www.openbookpublishers.com")||h.equals("books.openbookpublishers.com")||h.equals("cdn.openbookpublishers.com")||h.equals("www.openbookpublishers.com"))&&(p.endsWith(".pdf")||p.endsWith(".epub"));
        }catch(Exception e){return false;}
    }
    static boolean allowedUnglue(String value){
        try{URL u=new URL(value);return "https".equals(u.getProtocol())&&u.getUserInfo()==null&&u.getPort()==-1&&"unglue.it".equals(u.getHost())&&u.getPath().matches("/download_ebook/[0-9]+/?");}catch(Exception e){return false;}
    }
    static String resolveAcademic(String location)throws Exception{
        if(!allowedAcademic(location))throw new IOException("Unsupported open-access download link");
        URL u=new URL(location);String path=u.getPath();
        if("hdl.handle.net".equals(u.getHost()))location="https://library.oapen.org/handle"+path;
        if(path.toLowerCase(Locale.ROOT).matches(".*\\.(pdf|epub)$")||path.startsWith("/bitstream/")||path.startsWith("/server/api/core/bitstreams/"))return location;
        String html=BookSource.get(location,3000000,15000);
        for(Element a:Jsoup.parse(html,location).select("a[href]")){
            String link=a.absUrl("href");
            if(allowedAcademic(link)&&(new URL(link).getPath().contains("/bitstream/")||new URL(link).getPath().contains("/server/api/core/bitstreams/"))&&
                (a.text().toLowerCase(Locale.ROOT).contains("download")||new URL(link).getPath().toLowerCase(Locale.ROOT).matches(".*\\.(pdf|epub)$")))return link;
        }
        throw new IOException("No public file found for this edition");
    }
    static String resolveUnglue(String id)throws Exception{
        if(!id.matches("[0-9]{1,12}"))throw new IOException("Invalid Unglue.it identifier");
        String page="https://unglue.it/work/"+id+"/download/";
        String html=BookSource.get(page,2500000,15000);
        String pdf=null;
        for(Element a:Jsoup.parse(html,page).select("a[href]")){
            String link=a.absUrl("href"),label=a.text().toLowerCase(Locale.ROOT);
            if(!allowedUnglue(link))continue;
            if(label.contains("epub"))return link;
            if(label.contains("pdf"))pdf=link;
        }
        if(pdf!=null)return pdf;
        throw new IOException("No directly downloadable free edition found");
    }
    static HttpURLConnection openPublic(String link)throws IOException{
        for(int hop=0;hop<6;hop++){
            URL u=new URL(link);
            if(!"https".equals(u.getProtocol())||u.getUserInfo()!=null||u.getPort()!=-1)throw new IOException("Unsafe download URL");
            // Never follow links to local/private networks. The requested URL comes from a public catalog.
            for(InetAddress ip:InetAddress.getAllByName(u.getHost()))if(ip.isAnyLocalAddress()||ip.isLoopbackAddress()||ip.isLinkLocalAddress()||ip.isSiteLocalAddress()||ip.isMulticastAddress()||(ip.getAddress().length==16&&(ip.getAddress()[0]&0xfe)==0xfc))throw new IOException("Unsafe download host");
            HttpURLConnection connection=(HttpURLConnection)u.openConnection();connection.setInstanceFollowRedirects(false);connection.setConnectTimeout(10000);connection.setReadTimeout(30000);connection.setRequestProperty("User-Agent","FolioAndroid (https://github.com/Cuby2000/Folio)");
            int status=connection.getResponseCode();
            if(status>=300&&status<400){String next=connection.getHeaderField("Location");connection.disconnect();if(next==null)throw new IOException("Empty redirect");link=new URL(u,next).toString();continue;}
            if(status==200)return connection;
            connection.disconnect();throw new IOException("Book server returned HTTP "+status);
        }
        throw new IOException("Too many download redirects");
    }
    static String save(Context c,BookSource book)throws Exception{
        String link;
        if(book.id.startsWith("ug:"))link=resolveUnglue(book.id.substring(3));
        else if(book.id.startsWith("ti:")||book.id.startsWith("elg:")||book.id.startsWith("mb:"))link=PublicOpds.download(book.id);
        else if(book.id.startsWith("wl:"))link=PolishBooks.download(book.id);
        else{
            String encoded=book.id.substring(book.id.indexOf(':')+1);
            String location=new String(android.util.Base64.decode(encoded,android.util.Base64.URL_SAFE|android.util.Base64.NO_WRAP|android.util.Base64.NO_PADDING),StandardCharsets.UTF_8);
            link=resolveAcademic(location);
        }
        File file=File.createTempFile("open-book-",".tmp",c.getCacheDir());
        try{
            HttpURLConnection conn=openPublic(link);
            try(InputStream in=conn.getInputStream();OutputStream out=new FileOutputStream(file)){
                byte[] buf=new byte[32768];long total=0;for(int n;(n=in.read(buf))!=-1;){
                    if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                    if((total+=n)>100L*1024*1024)throw new IOException("Book exceeds 100 MB");out.write(buf,0,n);
                }
            }finally{conn.disconnect();}
            byte[] magic=new byte[5];try(InputStream in=new FileInputStream(file)){if(in.read(magic)!=5)throw new IOException("Empty book");}
            String text;boolean pdf=new String(magic,StandardCharsets.US_ASCII).equals("%PDF-");
            if(pdf){
                PDFBoxResourceLoader.init(c);StringBuilder body=new StringBuilder();
                try(PDDocument doc=PDDocument.load(file,MemoryUsageSetting.setupMixed(16000000).setTempDir(c.getCacheDir()))){
                    if(!doc.getCurrentAccessPermission().canExtractContent())throw new IOException("Text extraction unavailable");
                    PDFTextStripper stripper=new PDFTextStripper();stripper.setSortByPosition(true);stripper.setParagraphEnd("\n\n");
                    for(int i=1;i<=doc.getNumberOfPages();i+=25){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();stripper.setStartPage(i);stripper.setEndPage(Math.min(i+24,doc.getNumberOfPages()));body.append(stripper.getText(doc)).append("\n\n");if(body.length()>Documents.MAX)throw new IOException("PDF text exceeds reader limit");}
                }
                text=body.toString().trim();
            }else if(magic[0]=='P'&&magic[1]=='K'){
                try(ZipFile zip=new ZipFile(file)){text=Documents.epub(zip).trim();}
            }else throw new IOException("Provider did not return a readable EPUB or PDF");
            if(text.length()<100||text.length()>Documents.MAX)throw new IOException("No readable book text");
            String saved=Documents.save(c,book.title,book.title+"\n"+book.author+"\nSource: "+link+"\n\n"+text);
            if(pdf)try{Files.move(file.toPath(),new File(c.getFilesDir(),"original-"+saved+".pdf").toPath(),StandardCopyOption.ATOMIC_MOVE);}catch(IOException ignored){}
            return saved;
        }finally{file.delete();}
    }
}

package app.folio;
import java.net.URL;
import java.io.*;
import java.util.*;
import org.json.*;
/** Official Wolne Lektury metadata and per-work download API. */
final class PolishBooks {
    static List<BookSource> books;
    static long fetched;
    static boolean allowed(String url){
        try{URL u=new URL(url);return "https".equals(u.getProtocol())&&u.getUserInfo()==null&&u.getPort()==-1&&(u.getHost().equals("wolnelektury.pl")||u.getHost().equals("www.wolnelektury.pl"))&&u.getPath().startsWith("/media/");}catch(Exception e){return false;}
    }
    static String secure(String u){return u.startsWith("http://wolnelektury.pl/")?"https://"+u.substring(7):u;}
    static synchronized List<BookSource> index()throws Exception{
        if(books!=null&&System.currentTimeMillis()-fetched<86400000)return books;
        JSONArray a=new JSONArray(BookSource.get("https://wolnelektury.pl/api/books/",12000000,18000));
        List<BookSource> result=new ArrayList<>();
        for(int i=0;i<a.length();i++){
            JSONObject v=a.optJSONObject(i);if(v==null)continue;String slug=v.optString("slug"),title=v.optString("title"),cover=secure(v.optString("simple_thumb"));
            if(!slug.matches("[a-z0-9-]{1,200}")||title.isEmpty())continue;
            result.add(new BookSource("wl:"+slug,title,v.optString("author"),"pl",allowed(cover)?cover:""));
        }
        books=result;fetched=System.currentTimeMillis();return books;
    }
    static OnlineCatalog.Page search(String q,String lang,String cursor)throws Exception{
        if(!lang.isEmpty()&&!lang.equals("pl"))return new OnlineCatalog.Page(Collections.emptyList(),"");
        List<BookSource> matches=new ArrayList<>();String[] terms=BookSource.norm(q.trim()).split("\\s+");
        for(BookSource book:index()){
            String hay=BookSource.norm(book.title+" "+book.author);boolean ok=true;for(String term:terms)if(!hay.contains(term)){ok=false;break;}
            if(ok)matches.add(book);
        }
        return CatalogCache.page(matches,cursor);
    }
    static String download(String id)throws Exception{
        String slug=id.substring(3);if(!slug.matches("[a-z0-9-]{1,200}"))throw new IOException("Invalid book");
        JSONObject o=new JSONObject(BookSource.get("https://wolnelektury.pl/api/books/"+slug+"/",2000000,15000));
        for(String key:new String[]{"epub","pdf"}){String link=secure(o.optString(key));if(allowed(link))return link;}
        throw new IOException("No direct EPUB or PDF available");
    }
}
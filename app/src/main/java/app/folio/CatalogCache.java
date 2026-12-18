package app.folio;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import org.json.*;

/** Bundled Gutenberg metadata and bounded local result cache. No network needed to browse the index. */
final class CatalogCache {
    static final int PAGE=30;
    private static List<BookSource> gutenberg;
    static synchronized List<BookSource> index(Context c)throws IOException{
        if(gutenberg==null){
            List<BookSource> loaded=BookSource.catalog(c.getAssets().open("books/index.pack"));
            if(loaded.isEmpty())throw new IOException("Bundled catalog empty");
            gutenberg=Collections.unmodifiableList(loaded);
        }
        return gutenberg;
    }
    static List<BookSource> matches(Context c,String query,String language)throws IOException{
        List<BookSource> all=index(c),exact=new ArrayList<>(),prefix=new ArrayList<>(),rest=new ArrayList<>();
        String q=BookSource.norm(query.trim());String[] terms=q.split("\\s+");
        Set<String> featured=new HashSet<>();if(q.isEmpty()&&language.isEmpty())for(BookSource b:BookSource.featured(all)){exact.add(b);featured.add(b.id);}
        for(BookSource b:all){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            if(!language.isEmpty()&&!Arrays.asList(b.lang.split(",")).contains(language))continue;
            if(featured.contains(b.id))continue;
            if(q.isEmpty()){rest.add(b);continue;}
            String title=BookSource.norm(b.title),hay=title+" "+BookSource.norm(b.author)+" "+b.id;
            boolean ok=true;for(String term:terms)if(!hay.contains(term)){ok=false;break;}
            if(!ok)continue;
            if(title.equals(q)||b.id.equals(q))exact.add(b);else if(title.startsWith(q))prefix.add(b);else rest.add(b);
        }
        exact.addAll(prefix);exact.addAll(rest);return exact;
    }
    static OnlineCatalog.Page page(List<BookSource> matches,String cursor){
        int offset=cursor.isEmpty()?0:Math.max(0,Integer.parseInt(cursor));int end=Math.min(matches.size(),offset+PAGE);
        return new OnlineCatalog.Page(new ArrayList<>(matches.subList(Math.min(offset,end),end)),end<matches.size()?Integer.toString(end):"");
    }
    static File file(Context c,int source,String query,String language,String cursor){
        String key=source+"\n"+query+"\n"+language+"\n"+cursor;
        return new File(new File(c.getCacheDir(),"catalog-pages"),UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8))+".json");
    }
    static OnlineCatalog.Page read(Context c,int source,String query,String language,String cursor){
        File f=file(c,source,query,language,cursor);
        if(!f.isFile()||f.length()>2000000)return null;
        try{
            JSONObject o=new JSONObject(new String(Files.readAllBytes(f.toPath()),StandardCharsets.UTF_8));
            JSONArray rows=o.getJSONArray("books");List<BookSource> books=new ArrayList<>();
            for(int i=0;i<Math.min(rows.length(),100);i++){JSONObject b=rows.getJSONObject(i);books.add(new BookSource(b.getString("id"),b.getString("title"),b.getString("author"),b.getString("lang"),b.optString("cover")));}
            return new OnlineCatalog.Page(books,o.optString("next"));
        }catch(Exception ignored){return null;}
    }
    static synchronized void write(Context c,int source,String query,String language,String cursor,OnlineCatalog.Page page){
        File f=file(c,source,query,language,cursor),dir=f.getParentFile(),tmp=null;
        try{
            JSONArray a=new JSONArray();for(BookSource b:page.books)a.put(new JSONObject().put("id",b.id).put("title",b.title).put("author",b.author).put("lang",b.lang).put("cover",b.cover));
            byte[] data=new JSONObject().put("books",a).put("next",page.next).toString().getBytes(StandardCharsets.UTF_8);
            if(data.length>2000000)return;dir.mkdirs();tmp=File.createTempFile("page-",".tmp",dir);Files.write(tmp.toPath(),data);Files.move(tmp.toPath(),f.toPath(),StandardCopyOption.REPLACE_EXISTING);
            File[] files=dir.listFiles((d,n)->n.endsWith(".json"));if(files!=null&&files.length>80){Arrays.sort(files,Comparator.comparingLong(File::lastModified));for(int i=0;i<files.length-80;i++)files[i].delete();}
        }catch(Exception ignored){}finally{if(tmp!=null)tmp.delete();}
    }
}

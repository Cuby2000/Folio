package app.folio;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;
import org.json.*;

final class BookSource {
    final String id,title,author,lang,cover;
    BookSource(String id,String title,String author,String lang){this(id,title,author,lang,"");}
    BookSource(String id,String title,String author,String lang,String cover){
        this.id=id;this.title=title;this.author=author==null?"":author;this.lang=lang==null?"":lang;this.cover=cover==null?"":cover;
    }
    String coverUrl(){
        if(id.matches("[0-9]+"))return "https://www.gutenberg.org/cache/epub/"+id+"/pg"+id+".cover.medium.jpg";
        if(id.matches("ia:[A-Za-z0-9_.-]+"))return "https://archive.org/services/img/"+id.substring(3);
        if(id.startsWith("wl:")&&PolishBooks.allowed(cover))return cover;
        if(cover.matches("[0-9]{1,12}"))return "https://covers.openlibrary.org/b/id/"+cover+"-M.jpg?default=false";
        return "";
    }
    String provider(){
        if(id.matches("[0-9]+"))return "Project Gutenberg";
        if(id.startsWith("ws:"))return "Wikisource";if(id.startsWith("pmc:"))return "Europe PMC";
        if(id.startsWith("ol:"))return "Open Library";if(id.startsWith("se:"))return "Standard Ebooks";
        if(id.startsWith("arxiv:"))return "arXiv";if(id.startsWith("ia:"))return "Internet Archive";
        if(id.startsWith("ug:"))return "Unglue.it";if(id.startsWith("oa:"))return "OAPEN";if(id.startsWith("doab:"))return "DOAB";if(id.startsWith("ti:"))return "Textos.info";if(id.startsWith("elg:"))return "Ebooks libres et gratuits";if(id.startsWith("mb:"))return "ManyBooks";if(id.startsWith("wl:"))return "Wolne Lektury";return "Free book";
    }
    boolean wiki(){return id.startsWith("ws:");}
    boolean included(){return id.equals("4507")||id.equals("1661")||id.equals("23");}
    static final String[] picks={"4507 23 1661","4507 2274 2680 1570 16317 8581 368 59844 205",
        "23 148 2376 2397 2010 17976 245 7452 408",
        "1661 35 1184 84 1342 11 36 174 345 2701 98 120 43 2600 5200 2814 1727 1260 76 74 1400 2591 55 46 28054 215 996 2000 236 514 4217 7849",
        "2680 132 1232 1998 3207 205 1080 408"};
    private static final java.util.regex.Pattern MARKS=java.util.regex.Pattern.compile("\\p{M}+");
    private static boolean ascii(String s){
        for(int i=0;i<s.length();i++)if(s.charAt(i)>127)return false;
        return true;
    }
    static String norm(String text){
        return MARKS.matcher(java.text.Normalizer.normalize(text,java.text.Normalizer.Form.NFD)).replaceAll("").toLowerCase(Locale.ROOT);
    }
    static List<BookSource> catalog(InputStream stream)throws IOException{
        List<BookSource> all=new ArrayList<>();
        try(BufferedReader in=new BufferedReader(new InputStreamReader(new GZIPInputStream(stream,65536),StandardCharsets.UTF_8))){
            for(String line;(line=in.readLine())!=null;){
                String[] row=line.split("\t",-1);
                if(row.length>=4&&row[0].matches("[0-9]+")&&!row[1].isEmpty())all.add(new BookSource(row[0],row[1],row[2],row[3]));
            }
        }
        return all;
    }
    static List<BookSource> featured(List<BookSource> all){
        List<String> order=Arrays.asList("2680","4507","23","1661","35","148","1342","2274","84","2397","1184");
        List<BookSource> books=new ArrayList<>();
        for(BookSource b:all)if(order.contains(b.id))books.add(b);
        books.sort(Comparator.comparingInt(b->order.indexOf(b.id)));
        return books;
    }
    static List<BookSource> find(List<BookSource> all,String query,int shelf){
        List<BookSource> out=new ArrayList<>();
        if(query.isEmpty()){
            List<String> ids=Arrays.asList(picks[shelf].split(" "));
            for(BookSource b:all)if(ids.contains(b.id))out.add(b);
            out.sort(Comparator.comparingInt(b->ids.indexOf(b.id)));
            return out;
        }
        String q=norm(query);
        String[] words=q.split("\\s+");
        List<BookSource> prefix=new ArrayList<>(),rest=new ArrayList<>();
        outer:for(BookSource b:all){
            if(Thread.currentThread().isInterrupted())break;
            String hay=(b.title+" "+b.author+" "+b.id).toLowerCase(Locale.ROOT);
            for(String w:words)if(!hay.contains(w)){
                if(ascii(hay))continue outer;
                hay=norm(hay);
                if(!hay.contains(w))continue outer;
            }
            if(b.title.equalsIgnoreCase(query)||b.id.equals(query))out.add(b);
            else if(hay.startsWith(q)){if(prefix.size()<50)prefix.add(b);}
            else if(rest.size()<50)rest.add(b);
        }
        out.addAll(prefix);out.addAll(rest);
        return out.subList(0,Math.min(out.size(),50));
    }
    static String encode(String s)throws IOException{return URLEncoder.encode(s,"UTF-8").replace("+","%20");}
    static List<BookSource> online(String query,boolean wiki)throws Exception{return online(query,wiki,"");}
    static List<BookSource> online(String query,boolean wiki,String language)throws Exception{
        String url=wiki?"https://en.wikisource.org/w/rest.php/v1/search/title?q="+encode(query)+"&limit=20":
            "https://gutendex.com/books/?search="+encode(query)+(language.isEmpty()?"":"&languages="+encode(language));
        return parse(get(url,1000000,12000),wiki);
    }
    static List<BookSource> browse(String query,String topic,String lang,String sort)throws Exception{
        String url="https://gutendex.com/books/?sort="+encode(sort)+(query.isEmpty()?"":"&search="+encode(query))+(topic.isEmpty()?"":"&topic="+encode(topic))+(lang.isEmpty()?"":"&languages="+encode(lang));
        return parse(get(url,1500000,15000),false);
    }
    static List<BookSource> parse(String json,boolean wiki)throws Exception{
        JSONArray list=new JSONObject(json).getJSONArray(wiki?"pages":"results");
        List<BookSource> books=new ArrayList<>();
        for(int i=0;i<list.length();i++){
            JSONObject b=list.getJSONObject(i);
            String title=b.getString("title");
            if(wiki){
                String key=b.getString("key");
                if(key.contains("/")||key.contains(":")||key.contains("#"))continue;
                books.add(new BookSource("ws:"+key,title,b.isNull("description")?"":b.optString("description"),"en"));
            }else if(!b.optBoolean("copyright",true) && b.getInt("id")>0){
                JSONObject author=b.getJSONArray("authors").optJSONObject(0);
                books.add(new BookSource(""+b.getInt("id"),title,author==null?"":author.optString("name"),b.getJSONArray("languages").optString(0)));
            }
        }
        return books;
    }
    static HttpURLConnection open(String url,int timeout)throws IOException{
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
        c.setConnectTimeout(7000);c.setReadTimeout(timeout);
        c.setRequestProperty("User-Agent","FolioAndroid/1.9 (https://github.com/Cuby2000/Folio)");
        try{
            if(c.getResponseCode()!=200 || !"https".equals(c.getURL().getProtocol()))
                throw new IOException("Server returned HTTP "+c.getResponseCode());
            return c;
        }catch(IOException e){c.disconnect();throw e;}
    }
    static String get(String url,int max,int timeout)throws IOException{
        HttpURLConnection c=open(url,timeout);
        try(InputStream in=c.getInputStream();ByteArrayOutputStream data=new ByteArrayOutputStream()){
            byte[] buf=new byte[16384];
            for(int n;(n=in.read(buf))!=-1;){
                if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                if(data.size()+n>max)throw new IOException("File too large");
                data.write(buf,0,n);
            }
            return data.toString("UTF-8");
        }finally{c.disconnect();}
    }
    String body(String raw)throws IOException{
        int a=raw.indexOf("*** START OF "),b=raw.lastIndexOf("*** END OF ");
        int start=raw.indexOf('\n',a);
        if(a<0 || start<=a || b<start+100 || !raw.substring(0,a).contains("#"+id+"]") ||
           raw.indexOf(0)>=0 || raw.indexOf('\ufffd')>=0)throw new IOException("Incomplete or mismatched book");
        String text=raw.substring(start,b).trim();
        if(text.length()>4000000)throw new IOException("Book too large for Folio");
        return text;
    }
    static String firstValid(List<Callable<String>> tasks)throws Exception{
        ExecutorService pool=Executors.newFixedThreadPool(tasks.size());
        try{return pool.invokeAny(tasks,45,TimeUnit.SECONDS);}
        finally{pool.shutdownNow();}
    }
    String gutenberg()throws Exception{
        if(!id.matches("[0-9]+"))throw new IOException("Invalid edition");
        String path="/cache/epub/"+id+"/pg"+id+".txt";
        return firstValid(Arrays.asList(
            ()->body(get("https://www.gutenberg.org"+path,12000000,16000)),
            ()->body(get("https://gutenberg.pglaf.org"+path,12000000,16000))));
    }
    String wikiText(File cache)throws Exception{
        String key=id.substring(3),language="en";int colon=key.indexOf(':');if(colon>0){language=key.substring(0,colon);key=key.substring(colon+1);}
        if(!Arrays.asList(OnlineCatalog.WIKI_LANGS).contains(language)||key.isEmpty()||key.contains(":")||key.contains("#"))throw new IOException("Unsupported Wikisource title");
        String url="https://ws-export.wmcloud.org/?lang="+encode(language)+"&page="+encode(key)+"&format=epub&images=false";
        File file=File.createTempFile("wiki",".epub",cache);
        try{
            HttpURLConnection c=open(url,40000);
            try(InputStream in=c.getInputStream();OutputStream out=new FileOutputStream(file)){
                int size=0;byte[] buf=new byte[16384];
                for(int n;(n=in.read(buf))!=-1;){
                    if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                    if((size+=n)>20000000)throw new IOException("Export exceeds 20 MB");
                    out.write(buf,0,n);
                }
            }finally{c.disconnect();}
            try(ZipFile z=new ZipFile(file)){
                String text=Documents.epub(z).trim();
                if(text.length()<100 || text.length()>Documents.MAX)throw new IOException("Short, incomplete or oversized export");
                return text;
            }
        }finally{file.delete();}
    }
}

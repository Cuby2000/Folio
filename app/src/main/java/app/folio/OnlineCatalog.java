package app.folio;

import java.io.*;
import java.util.*;
import org.json.*;

final class OnlineCatalog {
    static final String[] NAMES={"Project Gutenberg","Wikisource","Europe PMC","Open Library","Standard Ebooks · new releases","arXiv","Internet Archive · public domain","Unglue.it · free ebooks","OAPEN · open access","DOAB · open access","Textos.info · Spanish","Ebooks libres et gratuits · French","ManyBooks","Wolne Lektury · Polish"};
    static final String[] WIKI_LANGS={"en","es","ro","fr","de","it","pt","ar","ru","zh","ja","nl","sv","pl","el","uk","fa","he","ca","fi","tr","hu"};
    static final class Page {
        final List<BookSource> books;final String next;
        Page(List<BookSource> books,String next){this.books=books;this.next=next==null?"":next;}
    }
    static Page load(int source,String query,String language,String cursor)throws Exception{
        if(source==0){
            int page=cursor.isEmpty()?1:Integer.parseInt(cursor);
            String url="https://gutendex.com/books/?copyright=false&sort=popular&page="+page+(query.isEmpty()?"":"&search="+BookSource.encode(query))+(language.isEmpty()?"":"&languages="+BookSource.encode(language));
            String raw=BookSource.get(url,2000000,15000);JSONObject o=new JSONObject(raw);
            return new Page(BookSource.parse(raw,false),o.isNull("next")?"":Integer.toString(page+1));
        }
        if(source==1){
            String lang=Arrays.asList(WIKI_LANGS).contains(language)?language:"en";
            boolean browse=query.isEmpty();
            String url="https://"+lang+".wikisource.org/w/api.php?action=query&format=json&formatversion=2&"+(browse?"list=allpages&apnamespace=0&apfilterredir=nonredirects&aplimit=40":"list=search&srnamespace=0&srlimit=40&srsearch="+BookSource.encode(query));
            if(!cursor.isEmpty()){
                JSONObject continuation=new JSONObject(cursor);
                for(Iterator<String> it=continuation.keys();it.hasNext();){String k=it.next();if(k.equals("continue")||k.equals(browse?"apcontinue":"sroffset"))url+="&"+k+"="+BookSource.encode(continuation.getString(k));}
            }
            JSONObject o=new JSONObject(BookSource.get(url,2000000,15000));JSONArray items=o.getJSONObject("query").getJSONArray(browse?"allpages":"search");List<BookSource> out=new ArrayList<>();
            for(int i=0;i<items.length();i++){String title=items.getJSONObject(i).optString("title");if(title.isEmpty()||title.contains("/")||title.contains(":")||title.contains("#")||title.length()>240)continue;
                out.add(new BookSource("ws:"+("en".equals(lang)?"":lang+":")+title.replace(' ','_'),title,"",lang));}
            return new Page(out,o.has("continue")?o.getJSONObject("continue").toString():"");
        }
        if(source==2){
            String q=(query.isEmpty()?"":"("+query+") AND ")+"OPEN_ACCESS:Y AND IN_EPMC:Y";
            String url=ResearchSource.BASE+"search?format=json&resultType=core&pageSize=30&query="+BookSource.encode(q)+"&cursorMark="+BookSource.encode(cursor.isEmpty()?"*":cursor);
            JSONObject o=new JSONObject(BookSource.get(url,3000000,15000));JSONArray items=o.getJSONObject("resultList").getJSONArray("result");List<BookSource> out=new ArrayList<>();
            for(int i=0;i<items.length();i++){JSONObject v=items.getJSONObject(i);String id=v.optString("pmcid"),title=v.optString("title"),lang=v.optString("language");
                if(!"Y".equalsIgnoreCase(v.optString("isOpenAccess"))||!id.matches("PMC[0-9]+")||title.isEmpty())continue;
                out.add(new BookSource("pmc:"+id,title,v.optString("authorString"),"eng".equals(lang)?"en":lang.matches("[a-z]{2,3}")?lang:""));}
            String next=o.optString("nextCursorMark","");return new Page(out,items.length()==0||next.equals(cursor)?"":next);
        }
        if(source==3){
            if(query.isEmpty())return new Page(Collections.emptyList(),"");
            int page=cursor.isEmpty()?1:Integer.parseInt(cursor);
            String url="https://openlibrary.org/search.json?limit=30&page="+page+"&fields=key,title,author_name,cover_i,language,ia,public_scan_b&q="+BookSource.encode("("+query+") AND public_scan_b:true");
            JSONObject o=new JSONObject(BookSource.get(url,2000000,15000));JSONArray items=o.getJSONArray("docs");List<BookSource> out=new ArrayList<>();
            for(int i=0;i<items.length();i++){JSONObject v=items.getJSONObject(i);String key=v.optString("key"),title=v.optString("title");if(!key.matches("/works/OL[0-9]+W")||title.isEmpty())continue;
                JSONArray authors=v.optJSONArray("author_name"), editions=v.optJSONArray("ia");if(!v.optBoolean("public_scan_b")||editions==null)continue;
                for(int j=0;j<Math.min(editions.length(),3);j++){String id=editions.optString(j);if(ExtraCatalog.validArchive(id)){out.add(new BookSource("ia:"+id,title,authors==null?"":authors.optString(0),"",v.optString("cover_i","")));break;}}}
            return new Page(out,page*30<o.optInt("numFound",0)&&items.length()>0?Integer.toString(page+1):"");
        }
        if(source==4)return StandardCatalog.releases(query);
        if(source==5)return ArxivCatalog.search(query,cursor);
        if(source==6)return ExtraCatalog.archive(query,language,cursor);
        if(source==7)return ExtraCatalog.unglue(query,cursor);
        if(source==10||source==11||source==12)return PublicOpds.search(source,query,language,cursor);
        if(source==13)return PolishBooks.search(query,language,cursor);
        throw new IOException("Unknown catalog");
    }
}

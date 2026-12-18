package app.folio;

import java.io.*;
import java.net.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import org.jsoup.Jsoup;
import org.jsoup.nodes.*;
import org.jsoup.parser.Parser;

/** Two official free OPDS catalogs. Follow only provider links, not arbitrary catalog URLs. */
final class PublicOpds {
    static String root(int p){return p==12?"https://manybooks.net/opds":p==10?"https://www.textos.info/opds":"https://www.ebooksgratuits.com/opds/";}
    static String language(int p){return p==12?"":p==10?"es":"fr";}
    static boolean allowed(int p,String url){
        try{
            URL u=new URL(url);String h=u.getHost().toLowerCase(Locale.ROOT);
            return "https".equals(u.getProtocol())&&u.getUserInfo()==null&&u.getPort()==-1&&
                (p==12?(h.equals("manybooks.net")||h.equals("www.manybooks.net")):p==10?(h.equals("textos.info")||h.equals("www.textos.info")):(h.equals("ebooksgratuits.com")||h.equals("www.ebooksgratuits.com")));
        }catch(Exception e){return false;}
    }
    static String absolute(int p,String page,String href){
        try{URL u=new URL(new URL(page),href);String s=u.toString();if(s.startsWith("http://"))s="https://"+s.substring(7);return allowed(p,s)?s:"";}catch(Exception e){return "";}
    }
    static Document feed(int p,String url)throws Exception{
        if(!allowed(p,url))throw new IOException("Invalid catalog URL");
        String raw=BookSource.get(url,4000000,12000);
        return Jsoup.parse(raw,url,Parser.xmlParser());
    }
    static String text(Element e,String tag){Element item=e.selectFirst(tag);return item==null?"":item.text();}
    static String acquisition(int p,Element entry,String page){
        for(Element l:entry.select("link[href]")){
            String rel=l.attr("rel"),type=l.attr("type");
            if(!rel.contains("acquisition")||rel.contains("buy")||rel.contains("borrow")||rel.contains("sample")||rel.contains("subscribe"))continue;
            if(!type.equals("application/epub+zip")&&!type.equals("application/pdf"))continue;
            String url=absolute(p,page,l.attr("href"));if(!url.isEmpty())return url;
        }
        return "";
    }
    static String searchUrl(int p,Document doc,String page,String q)throws Exception{
        if(q.isEmpty())return "";
        for(Element l:doc.select("link[href]")){
            if(!l.attr("rel").equals("search"))continue;
            String href=l.attr("href");
            if(href.contains("{searchTerms}"))return absolute(p,page,href.replace("{searchTerms}",BookSource.encode(q)));
            String path=absolute(p,page,href);
            if(!path.isEmpty()&&l.attr("type").contains("opensearch")){
                Document search=feed(p,path);
                for(Element u:search.select("Url[template],url[template]")){
                    String template=u.attr("template");if(template.contains("{searchTerms}"))return absolute(p,path,template.replace("{searchTerms}",BookSource.encode(q)));
                }
            }
        }
        return "";
    }
    static OnlineCatalog.Page search(int p,String q,String lang,String cursor)throws Exception{
        if(!lang.isEmpty()&&!language(p).isEmpty()&&!lang.equals(language(p)))return new OnlineCatalog.Page(Collections.emptyList(),"");
        String page=cursor.isEmpty()?root(p):cursor;
        Document doc=feed(p,page);
        if(cursor.isEmpty()){
            String target=searchUrl(p,doc,page,q);
            if(!target.isEmpty()&&!target.equals(page)){page=target;doc=feed(p,page);}
            else{
                // Prefer an explicitly advertised complete/recent acquisition feed over author/category navigation.
                for(Element entry:doc.select("entry")){
                    String name=text(entry,"title").toLowerCase(Locale.ROOT);
                    if(!name.matches(".*(popular|most downloaded|all books|all titles|new titles|tous les livres|tous les titres|tous les ebooks|todos los libros|todos los textos|todos los títulos|nouveaut|novedad|últimos|recent).*"))continue;
                    for(Element link:entry.select("link[href]")){
                        if(!link.attr("type").contains("atom"))continue;
                        target=absolute(p,page,link.attr("href"));if(!target.isEmpty())break;
                    }
                    if(!target.isEmpty())break;
                }
                if(!target.isEmpty()&&!target.equals(page)){page=target;doc=feed(p,page);}
            }
        }
        List<BookSource> out=new ArrayList<>();String query=BookSource.norm(q);
        for(Element e:doc.select("entry")){
            String url=acquisition(p,e,page),title=text(e,"title"),author=text(e,"author > name");
            if(url.isEmpty()||title.isEmpty())continue;
            String hay=BookSource.norm(title+" "+author);boolean match=true;for(String t:query.split("\\s+"))if(!hay.contains(t)){match=false;break;}
            if(!match)continue;
            String id=(p==12?"mb:":p==10?"ti:":"elg:")+android.util.Base64.encodeToString(url.getBytes(StandardCharsets.UTF_8),android.util.Base64.URL_SAFE|android.util.Base64.NO_WRAP|android.util.Base64.NO_PADDING);
            out.add(new BookSource(id,title,author,language(p)));
        }
        String next="";
        for(Element l:doc.select("feed > link[href]"))if(l.attr("rel").equals("next")){next=absolute(p,page,l.attr("href"));break;}
        return new OnlineCatalog.Page(out,next.equals(page)?"":next);
    }
    static String download(String id)throws IOException{
        int p=id.startsWith("mb:")?12:id.startsWith("ti:")?10:11;
        String url=new String(android.util.Base64.decode(id.substring(id.indexOf(':')+1),android.util.Base64.URL_SAFE|android.util.Base64.NO_WRAP|android.util.Base64.NO_PADDING),StandardCharsets.UTF_8);
        if(!allowed(p,url))throw new IOException("Invalid public catalog link");
        return url;
    }
}

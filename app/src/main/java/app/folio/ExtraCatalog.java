package app.folio;
import java.io.*;
import java.util.*;
import org.json.*;
import org.xmlpull.v1.XmlPullParser;
import android.util.Xml;

/** Public catalog APIs only. No access-control bypass or bulk ebook downloads. */
final class ExtraCatalog {
    static boolean validArchive(String id){return id.matches("[A-Za-z0-9_.-]{1,180}");}
    static boolean publicDomain(String license){
        return license.matches("(?i)https?://creativecommons\\.org/publicdomain/(?:mark|zero)/1\\.0/?");
    }
    static OnlineCatalog.Page archive(String query,String lang,String cursor)throws Exception{
        int page=cursor.isEmpty()?1:Integer.parseInt(cursor);
        String q="mediatype:texts AND licenseurl:*publicdomain* AND format:\"DjVuTXT\" AND -access-restricted-item:true";
        if(!query.isEmpty())q+=" AND \""+query.replaceAll("[\\p{Cntrl}\\\\\"]"," ").trim()+"\"";
        String url="https://archive.org/advancedsearch.php?q="+BookSource.encode(q)+"&fl[]=identifier&fl[]=title&fl[]=creator&fl[]=language&fl[]=licenseurl&rows=24&page="+page+"&output=json";
        JSONObject response=new JSONObject(BookSource.get(url,2500000,12000)).getJSONObject("response");
        JSONArray docs=response.getJSONArray("docs");List<BookSource> books=new ArrayList<>();
        for(int i=0;i<docs.length();i++){
            JSONObject d=docs.getJSONObject(i);String id=d.optString("identifier"),title=first(d,"title");
            String license=first(d,"licenseurl");
            if(!validArchive(id)||title.isEmpty()||!publicDomain(license))continue;
            String language=code(first(d,"language"));if(!lang.isEmpty()&&!lang.equals(language))continue;
            books.add(new BookSource("ia:"+id,title,first(d,"creator"),language));
        }
        return new OnlineCatalog.Page(books,docs.length()>0&&page*24<response.optInt("numFound")?Integer.toString(page+1):"");
    }
    static String first(JSONObject o,String key){JSONArray a=o.optJSONArray(key);return a==null?o.optString(key,""):a.optString(0,"");}
    static String code(String lang){switch(lang){case "eng":return "en";case "spa":return "es";case "fre":case "fra":return "fr";case "ger":case "deu":return "de";case "rum":case "ron":return "ro";case "ita":return "it";case "por":return "pt";default:return lang.matches("[a-z]{2}")?lang:"";}}
    static String archiveText(BookSource b)throws Exception{
        String id=b.id.substring(3);if(!validArchive(id))throw new IOException("Invalid archive identifier");
        JSONObject o=new JSONObject(BookSource.get("https://archive.org/metadata/"+id,5000000,15000));
        JSONObject m=o.getJSONObject("metadata");
        if(!publicDomain(first(m,"licenseurl"))||m.optBoolean("access-restricted-item")||"true".equalsIgnoreCase(m.optString("access-restricted-item")))
            throw new IOException("No verified public-domain download for this edition");
        JSONArray files=o.getJSONArray("files");
        for(int i=0;i<files.length();i++){
            JSONObject f=files.getJSONObject(i);String name=f.optString("name");
            if(!"DjVuTXT".equals(f.optString("format"))||!name.matches("[A-Za-z0-9_. -]{1,240}\\.txt")||f.optBoolean("private")||"true".equals(f.optString("private")))continue;
            String text=BookSource.get("https://archive.org/download/"+id+"/"+BookSource.encode(name),8000000,25000).trim();
            if(text.length()>=100&&text.length()<=Documents.MAX)return text;
        }
        throw new IOException("No readable public OCR text for this edition");
    }
    static OnlineCatalog.Page unglue(String query,String cursor)throws Exception{
        int page=cursor.isEmpty()?1:Integer.parseInt(cursor);
        String url="https://unglue.it/api/opds/epub/"+(query.isEmpty()?"":"s."+BookSource.encode(query)+"/")+"?page="+page;
        String raw=BookSource.get(url,3000000,12000);
        XmlPullParser p=Xml.newPullParser();p.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false);p.setInput(new StringReader(raw));
        List<BookSource> out=new ArrayList<>();String title="",author="",id="",lang="";int entry=-1;boolean next=false;
        for(int e=p.getEventType();e!=XmlPullParser.END_DOCUMENT;e=p.next()){
            if(e==XmlPullParser.START_TAG){
                String n=p.getName();if("entry".equals(n)){entry=p.getDepth();title=author=id=lang="";}
                else if(entry>=0&&"title".equals(n)&&p.getDepth()==entry+1)title=p.nextText();
                else if(entry>=0&&"name".equals(n)&&p.getDepth()==entry+2)author=p.nextText();
                else if(entry>=0&&"language".equals(n))lang=code(p.nextText());
                else if(entry>=0&&"id".equals(n)){String v=p.nextText();java.util.regex.Matcher m=java.util.regex.Pattern.compile("https?://unglue\\.it/(?:api/id/)?work/([0-9]+)/?").matcher(v);if(m.matches())id=m.group(1);}
                else if("link".equals(n)){String rel=p.getAttributeValue(null,"rel");String href=p.getAttributeValue(null,"href");
                    if(entry<0&&"next".equals(rel))next=true;
                    if(entry>=0&&id.isEmpty()&&href!=null){java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?:https?://unglue\\.it)?/(?:api/id/)?work/([0-9]+)/?").matcher(href);if(m.matches())id=m.group(1);}
                }
            }else if(e==XmlPullParser.END_TAG&&p.getDepth()==entry){
                if(!id.isEmpty()&&!title.isEmpty())out.add(new BookSource("ug:"+id,title,author,lang));entry=-1;
            }
        }
        return new OnlineCatalog.Page(out,next?Integer.toString(page+1):"");
    }
}

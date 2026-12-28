package app.folio;

import java.io.*;
import java.util.*;
import org.json.*;
import org.xmlpull.v1.XmlPullParser;
import android.util.Xml;

/** Only the provider's explicitly open-access full text is eligible for import. */
final class ResearchSource {
    static final String BASE="https://www.ebi.ac.uk/europepmc/webservices/rest/";
    static List<BookSource> search(String query)throws Exception{
        String request="("+query+") AND OPEN_ACCESS:Y AND IN_EPMC:Y";
        String raw=BookSource.get(BASE+"search?format=json&resultType=core&pageSize=25&query="+BookSource.encode(request),3000000,15000);
        JSONArray list=new JSONObject(raw).getJSONObject("resultList").getJSONArray("result");
        List<BookSource> out=new ArrayList<>();
        for(int i=0;i<list.length();i++){
            JSONObject item=list.getJSONObject(i);
            String id=item.optString("pmcid"),title=item.optString("title");
            if(!"Y".equalsIgnoreCase(item.optString("isOpenAccess"))||!id.matches("PMC[0-9]+")||title.trim().isEmpty())continue;
            String lang=item.optString("language","");
            if("eng".equals(lang))lang="en";
            if(!lang.matches("[a-z]{2,3}"))lang="";
            out.add(new BookSource("pmc:"+id,title,item.optString("authorString"),lang));
        }
        return out;
    }
    static String text(BookSource book)throws Exception{
        String id=book.id.substring(4);
        if(!id.matches("PMC[0-9]+"))throw new IOException("Invalid article ID");
        String raw=BookSource.get(BASE+id+"/fullTextXML",16000000,25000);
        return parse(raw,book,id);
    }
    static String parse(String raw,BookSource book,String id)throws Exception{
        // Android's pull parser does not resolve external entities when docdecl processing is disabled.
        XmlPullParser p=Xml.newPullParser();
        p.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false);
        p.setInput(new StringReader(raw));
        StringBuilder body=new StringBuilder(),license=new StringBuilder();
        int reading=-1,licenseDepth=-1,block=-1;
        boolean hasBody=false;
        for(int event=p.getEventType();event!=XmlPullParser.END_DOCUMENT;event=p.next()){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            if(event==XmlPullParser.START_TAG){
                String tag=p.getName();
                if("body".equals(tag)||"abstract".equals(tag)){
                    if(reading<0)reading=p.getDepth();
                    if("body".equals(tag))hasBody=true;
                }
                if("license".equals(tag)&&licenseDepth<0)licenseDepth=p.getDepth();
                if(reading>=0&&block<0&&("p".equals(tag)||"title".equals(tag)||"caption".equals(tag)))block=p.getDepth();
                if(licenseDepth>=0){
                    String href=p.getAttributeValue("http://www.w3.org/1999/xlink","href");
                    if(href!=null)license.append(href).append(' ');
                }
            }else if(event==XmlPullParser.TEXT){
                if(block>=0)body.append(p.getText());
                if(licenseDepth>=0)license.append(p.getText());
            }else if(event==XmlPullParser.END_TAG){
                int depth=p.getDepth();
                if(depth==block){body.append("\n\n");block=-1;}
                if(depth==reading)reading=-1;
                if(depth==licenseDepth)licenseDepth=-1;
            }
            if(body.length()>Documents.MAX-10000||license.length()>10000)throw new IOException("Article too large");
        }
        if(!hasBody||body.length()<100)throw new IOException("No readable full text");
        return book.title+"\n"+book.author+"\nhttps://europepmc.org/articles/"+id+
            "\n\nLicense: "+(license.length()==0?"See original article":license.toString().trim())+"\n\n"+body.toString().trim();
    }
}

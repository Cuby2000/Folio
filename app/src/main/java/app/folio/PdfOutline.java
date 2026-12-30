package app.folio;

import android.content.Context;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.io.MemoryUsageSetting;
import com.tom_roush.pdfbox.pdmodel.*;
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.*;
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.*;
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionGoTo;
import java.io.*;
import java.util.*;
import java.util.regex.*;

/** Resolves embedded PDF bookmarks against the saved reader text. */
final class PdfOutline {
    private static final Pattern TOKENS=Pattern.compile("\\p{L}[\\p{L}\\p{M}]*|\\p{N}+");
    private static final Pattern NUMBER=Pattern.compile("^(\\d{1,3}) ");
    static List<Chapters.Entry> read(Context context,File pdf,List<String> lines,PdfPageMap map){
        if(!pdf.isFile())return Collections.emptyList();
        PDFBoxResourceLoader.init(context);
        try(PDDocument doc=PDDocument.load(pdf,MemoryUsageSetting.setupTempFileOnly().setTempDir(context.getCacheDir()))){
            if(!doc.getCurrentAccessPermission().canExtractContent())return Collections.emptyList();
            List<Chapters.Entry> result=new ArrayList<>();
            visit(doc,doc.getDocumentCatalog().getDocumentOutline(),0,lines,map,result,new HashSet<>());
            return result;
        }catch(IOException|RuntimeException|StackOverflowError ignored){return Collections.emptyList();}
    }

    private static void visit(PDDocument doc,PDOutlineNode node,int depth,List<String> lines,
                              PdfPageMap map,List<Chapters.Entry> out,Set<Object> seen){
        if(node==null||depth>12)return;
        for(PDOutlineItem item=node.getFirstChild();item!=null;item=item.getNextSibling()){
            if(seen.size()>=10000||!seen.add(item.getCOSObject()))break;
            boolean added=false;
            try{
                String title=item.getTitle();
                PDPage page=item.findDestinationPage(doc);
                int number=page==null?-1:doc.getPages().indexOf(page);
                if(title!=null&&!title.trim().isEmpty()&&title.length()<=2000&&number>=0){
                    float top=top(doc,item,page);
                    String cleaned=title.trim().replaceAll("\\s+"," ");
                    int[] anchor=match(cleaned,lines,map.first(number+1),map.after(number+1,lines.size()),top);
                    out.add(new Chapters.Entry(anchor[0],cleaned,depth,false,anchor[1],number,top));
                    added=true;
                }
            }catch(IOException|RuntimeException ignored){/* Keep valid siblings and children. */}
            visit(doc,item,added?depth+1:depth,lines,map,out,seen);
        }
    }

    private static float top(PDDocument doc,PDOutlineItem item,PDPage page) throws IOException {
        PDDestination destination=item.getDestination();
        if(destination==null&&item.getAction() instanceof PDActionGoTo)
            destination=((PDActionGoTo)item.getAction()).getDestination();
        if(destination instanceof PDNamedDestination)
            destination=doc.getDocumentCatalog().findNamedDestinationPage((PDNamedDestination)destination);
        int y=destination instanceof PDPageXYZDestination?((PDPageXYZDestination)destination).getTop():
            destination instanceof PDPageFitWidthDestination?((PDPageFitWidthDestination)destination).getTop():-1;
        if(y<0||page.getRotation()!=0||page.getCropBox().getHeight()<=0)return 0;
        return Math.max(0f,Math.min(1f,(page.getCropBox().getUpperRightY()-y)/page.getCropBox().getHeight()));
    }

    static int[] match(String title,List<String> lines,int first,int after,float top){
        String want=Chapters.norm(title);
        if(first<0||after<=first||after>lines.size()||want.isEmpty())return new int[]{-1,0};
        Matcher number=NUMBER.matcher(want);
        boolean numbered=number.find();
        String[] words=want.split(" ");
        int best=-1,character=0,score=0;
        double distance=Double.POSITIVE_INFINITY;
        for(int i=first;i<after;i++){
            String text=lines.get(i);
            // A heading may begin partway through a passage, or wrap across several.
            Matcher tokens=TOKENS.matcher(text);
            while(tokens.find()){
                if(!Chapters.norm(tokens.group()).equals(words[0]))continue;
                StringBuilder candidate=new StringBuilder(Chapters.norm(text.substring(tokens.start())));
                for(int j=i+1;j<Math.min(after,i+4)&&candidate.length()<want.length();j++)
                    candidate.append(' ').append(Chapters.norm(lines.get(j)));
                String got=candidate.toString();
                int agreement=0;
                if(got.equals(want)||got.startsWith(want+" "))agreement=2000+want.length();
                else{
                    int equal=0;
                    while(equal<Math.min(got.length(),want.length())&&got.charAt(equal)==want.charAt(equal))equal++;
                    // A few bookmarks contain joined words or a truncated subtitle.
                    String tight=want.replace(" ",""),tightGot=got.replace(" ","");
                    if(tightGot.startsWith(tight))agreement=1000+tight.length();
                    else if(numbered&&equal>=Math.min(24,Math.max(14,want.length()/2)))agreement=equal;
                }
                double fromDestination=Math.abs((i-first)/(double)(after-first)-top);
                if(agreement>score||agreement>0&&agreement==score&&fromDestination<distance){
                    best=i;character=tokens.start();score=agreement;distance=fromDestination;
                }
            }
        }
        return new int[]{best,character};
    }
}

package app.folio;

import android.graphics.Rect;
import java.util.*;

/** Reconcile two OCR readings of the same pixels without rewriting historical spelling. */
final class PdfScanRepair {
    static List<PdfSelection.Word> reconcile(List<PdfSelection.Word> initial,List<PdfSelection.Word> detail,Rect area){
        if(detail.isEmpty())return initial;
        List<PdfSelection.Word> result=new ArrayList<>(initial);
        Map<Integer,List<PdfSelection.Word>> bands=new HashMap<>();
        for(PdfSelection.Word word:detail)bands.computeIfAbsent(word.box.centerY()/12,k->new ArrayList<>()).add(word);
        for(int i=0;i<initial.size();i++){
            PdfSelection.Word old=initial.get(i);
            if(!area.contains(old.box.centerX(),old.box.centerY())||!old.text.matches("\\p{L}+"))continue;
            int band=old.box.centerY()/12;
            PdfSelection.Word match=null;
            for(int row=band-1;row<=band+1;row++){
                List<PdfSelection.Word> candidates=bands.get(row);
                if(candidates==null)continue;
                for(PdfSelection.Word newer:candidates){
                    if(!restoredInitial(old,newer))continue;
                    if(match!=null&&!match.text.equals(newer.text)){match=null;row=band+2;break;}
                    match=newer;
                }
            }
            if(match!=null)result.set(i,new PdfSelection.Word(old.box,match.text,old.line));
        }
        return result;
    }

    private static boolean restoredInitial(PdfSelection.Word old,PdfSelection.Word newer){
        if(old.text.length()<3||old.text.length()>30||newer.text.length()!=old.text.length()+1||
            !Character.isLowerCase(old.text.charAt(0))||!Character.isUpperCase(newer.text.charAt(0))||
            !newer.text.substring(1).equals(old.text))return false;
        Rect a=old.box,b=newer.box;
        return Math.abs(a.centerY()-b.centerY())<=Math.max(4,a.height()/2)&&
            Math.abs(a.right-b.right)<=Math.max(4,a.height()/2)&&
            b.left<=a.left&&b.left>=a.left-3*a.height();
    }

    static List<Rect> initialCrops(List<PdfSelection.Word> words,Rect area,int font){
        List<Rect> crops=new ArrayList<>();
        for(PdfSelection.Word heading:words){
            String token=Chapters.norm(heading.text);
            if(!token.matches("cap(?: [ivxlcdm0-9]+)?")||
                !area.contains(heading.box.centerX(),heading.box.centerY()))continue;
            PdfSelection.Word first=null;
            for(PdfSelection.Word word:words){
                Rect box=word.box;
                if(!area.contains(box.centerX(),box.centerY())||!word.text.matches("\\p{L}+"))continue;
                int gap=box.centerY()-heading.box.centerY();
                if(gap<font||gap>font*5)continue;
                if(first==null||box.centerY()<first.box.centerY()-font/2||
                    Math.abs(box.centerY()-first.box.centerY())<=font/2&&box.left<first.box.left)first=word;
            }
            if(first!=null&&first.text.matches("\\p{Ll}[\\p{L}]{2,25}")){
                Rect b=first.box;
                Rect crop=new Rect(Math.max(area.left,b.left-5*font),Math.max(area.top,b.top-font),
                    Math.min(area.right,b.right+font*2),Math.min(area.bottom,b.bottom+font*2));
                crops.add(crop);
            }
            if(crops.size()>=2)break;
        }
        return crops;
    }

    private static boolean hasChapterPrefix(List<PdfSelection.Word> words,PdfSelection.Word first,String token){
        int y=first.box.centerY(),em=Math.max(8,first.box.height());
        List<PdfSelection.Word> next=new ArrayList<>();
        for(PdfSelection.Word word:words)if(word.box.left>=first.box.right&&word.box.left<first.box.right+4*em&&
            Math.abs(word.box.centerY()-y)<em*.55)next.add(word);
        next.sort(Comparator.comparingInt(word->word.box.left));
        if(next.isEmpty())return false;
        String second=Chapters.norm(next.get(0).text);
        return token.equals("ca")?second.equals("p"):second.equals("a")&&next.size()>1&&
            Chapters.norm(next.get(1).text).equals("p");
    }

    static List<Rect> headingCrops(List<PdfSelection.Word> words,int width,int height,int gutter){
        List<Rect> crops=new ArrayList<>();
        for(PdfSelection.Word word:words){
            String token=Chapters.norm(word.text).replace(" ","");
            if(!token.matches("cap[ivxlcdm0-9]*")&&
                !(token.matches("ca|c")&&hasChapterPrefix(words,word,token)))continue;
            Rect b=word.box;
            int em=Math.max(8,b.height());
            boolean left=b.centerX()<gutter;
            Rect crop=new Rect(Math.max(left?0:gutter,b.left-2*em),Math.max(0,b.top-em),
                Math.min(left?gutter:width,b.right+12*em),Math.min(height,b.bottom+em));
            boolean duplicate=false;
            for(Rect old:crops)if(Rect.intersects(old,crop)){duplicate=true;break;}
            if(!duplicate&&!crop.isEmpty())crops.add(crop);
            if(crops.size()>=4)break;
        }
        return crops;
    }
}

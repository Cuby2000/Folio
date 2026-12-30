package app.folio;

import android.graphics.Rect;
import java.util.*;
import java.util.regex.Pattern;

/** Read a scanned page using word positions. Return no result when the gutter is unclear. */
final class PdfColumns {
    static final String KEY="pdf.scanColumns";
    private static final Pattern DIGITS=Pattern.compile("\\d{1,4}");
    private static final Pattern HEADING=Pattern.compile("(?iu)^\\s*c\\s*a\\s*p(?:\\s*\\.)?\\s+([ivxlcdm\\s.]+)$");

    static List<String> read(List<PdfSelection.Word> words,int width,int height){
        List<PdfSelection.Word> body=new ArrayList<>();
        List<Integer> heights=new ArrayList<>();
        for(PdfSelection.Word word:words){
            if(!digits(word)&&word.box.centerY()>height*.07&&word.box.centerY()<height*.93){
                body.add(word);
                heights.add(word.box.height());
            }
        }
        if(body.size()<40)return Collections.emptyList();
        int font=percentile(heights,.5);
        if(font<2)return Collections.emptyList();
        int gutter=width/2,best=Integer.MAX_VALUE;
        int radius=Math.max(2,font/2);
        for(int x=(int)(width*.43);x<=width*.57;x+=Math.max(1,width/120)){
            int overlap=0;
            for(PdfSelection.Word word:body)
                if(word.box.left<x+radius&&word.box.right>x-radius)overlap++;
            int score=overlap*width+Math.abs(x-width/2);
            if(score<best){best=score;gutter=x;}
        }
        if(best/width>Math.max(2,body.size()/50))return Collections.emptyList();
        List<PdfSelection.Word> left=new ArrayList<>(),right=new ArrayList<>(),head=new ArrayList<>();
        List<Integer> leftEdges=new ArrayList<>(),rightEdges=new ArrayList<>();
        for(PdfSelection.Word word:body){
            if(word.box.centerX()<gutter)leftEdges.add(word.box.left);
            else rightEdges.add(word.box.right);
        }
        if(Math.min(leftEdges.size(),rightEdges.size())<20)return Collections.emptyList();
        int leftMargin=percentile(leftEdges,.10),rightMargin=percentile(rightEdges,.90);
        for(PdfSelection.Word word:words){
            Rect b=word.box;
            if(digits(word)&&(b.right<leftMargin+font/3||b.left>rightMargin-font/3||
                Math.abs(b.centerX()-gutter)<font||b.centerY()<height*.07||b.centerY()>height*.95))continue;
            if(b.centerY()<height*.085&&Math.abs(b.centerX()-gutter)<width*.18)head.add(word);
            else if(b.centerX()<gutter)left.add(word);
            else right.add(word);
        }
        List<String> leftLines=lines(left,font),rightLines=lines(right,font);
        if(Math.min(leftLines.size(),rightLines.size())<5)return Collections.emptyList();
        List<String> result=new ArrayList<>();
        result.addAll(lines(head,font));
        result.addAll(leftLines);
        result.addAll(rightLines);
        return result;
    }

    private static boolean digits(PdfSelection.Word word){return DIGITS.matcher(word.text).matches();}
    private static int percentile(List<Integer> values,double p){
        Collections.sort(values);
        return values.get((int)((values.size()-1)*p));
    }
    private static List<String> lines(List<PdfSelection.Word> words,int font){
        words.sort(Comparator.comparingInt(w->w.box.centerY()));
        List<String> result=new ArrayList<>();
        for(int start=0;start<words.size();){
            int end=start+1;
            int y=words.get(start).box.centerY();
            while(end<words.size()&&words.get(end).box.centerY()-y<=font*.53)end++;
            List<PdfSelection.Word> row=words.subList(start,end);
            row.sort(Comparator.comparingInt(w->w.box.left));
            StringJoiner text=new StringJoiner(" ");
            for(PdfSelection.Word word:row)text.add(word.text);
            String line=text.toString();
            java.util.regex.Matcher heading=HEADING.matcher(line);
            if(heading.matches())line="\nCAP "+heading.group(1).replaceAll("[\\s.]","")+"\n";
            result.add(line);
            start=end;
        }
        return result;
    }
}

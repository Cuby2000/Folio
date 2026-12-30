package app.folio;

import android.graphics.Rect;
import java.util.*;
import java.util.regex.Pattern;

/** Read a scanned page using word positions. Return no result when the gutter is unclear. */
final class PdfColumns {
    static final String KEY="pdf.scanColumns";
    private static final Pattern DIGITS=Pattern.compile("\\d{1,4}");

    static List<String> read(List<PdfSelection.Word> words,int width,int height){
        return read(words,width,height,null);
    }

    interface HeadingSink {void found(int number,int y);}
    interface RowSink {void found(String text,int y);}
    static List<String> read(List<PdfSelection.Word> words,int width,int height,HeadingSink sink){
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
        int gutter=gutter(body,width,font);
        if(gutter<0)return Collections.emptyList();
        List<PdfSelection.Word> left=new ArrayList<>(),right=new ArrayList<>(),head=new ArrayList<>();
        int[] opening={-1};
        if(words.stream().anyMatch(w->w.box.centerY()<height*.45&&Chapters.norm(w.text).startsWith("evanghel"))){
            List<PdfSelection.Word> top=new ArrayList<>();
            for(PdfSelection.Word word:words)
                if(word.box.centerY()<height*.45&&!digits(word))top.add(word);
            headingRows(top,(line,y)->{
                if(opening[0]<0&&Chapters.bibleBookOpening(line,"Matthew")==1)opening[0]=y;
            });
        }
        List<Integer> leftEdges=new ArrayList<>(),rightEdges=new ArrayList<>();
        for(PdfSelection.Word word:body){
            if(word.box.centerX()<gutter)leftEdges.add(word.box.left);
            else rightEdges.add(word.box.right);
        }
        if(Math.min(leftEdges.size(),rightEdges.size())<20)return Collections.emptyList();
        int leftMargin=percentile(leftEdges,.10),rightMargin=percentile(rightEdges,.90);
        List<PdfSelection.Word> leftNumbers=new ArrayList<>(),rightNumbers=new ArrayList<>();
        for(PdfSelection.Word word:words){
            Rect b=word.box;
            if(digits(word)&&(b.right<leftMargin+font/3||b.left>rightMargin-font/3||
                Math.abs(b.centerX()-gutter)<font||b.centerY()<height*.07||b.centerY()>height*.95)){
                if(b.centerY()>=height*.085&&b.centerY()<=height*.95&&word.text.length()<=3){
                    if(b.right<leftMargin+font/3)leftNumbers.add(word);
                    else if(b.left>rightMargin-font/3)rightNumbers.add(word);
                }
                continue;
            }
            if(opening[0]>=0&&Math.abs(b.centerY()-opening[0])<=font*.53||
                b.centerY()<height*.085&&Math.abs(b.centerX()-gutter)<width*.18)head.add(word);
            else if(b.centerX()<gutter)left.add(word);
            else right.add(word);
        }
        List<String> leftLines=lines(left,font,verseRun(leftNumbers),sink);
        List<String> rightLines=lines(right,font,verseRun(rightNumbers),sink);
        if(Math.min(leftLines.size(),rightLines.size())<5)return Collections.emptyList();
        List<String> result=new ArrayList<>();
        result.addAll(lines(head,font,Collections.emptyList(),sink));
        result.addAll(leftLines);
        result.addAll(rightLines);
        return result;
    }

    static int gutter(List<PdfSelection.Word> body,int width,int font){
        if(body.size()<40)return -1;
        int gutter=width/2,best=Integer.MAX_VALUE;
        int radius=Math.max(2,font/2);
        for(int x=(int)(width*.43);x<=width*.57;x+=Math.max(1,width/120)){
            int overlap=0;
            for(PdfSelection.Word word:body)
                if(word.box.left<x+radius&&word.box.right>x-radius)overlap++;
            int score=overlap*width+Math.abs(x-width/2);
            if(score<best){best=score;gutter=x;}
        }
        return best/width>Math.max(2,body.size()/50)?-1:gutter;
    }

    private static boolean digits(PdfSelection.Word word){return DIGITS.matcher(word.text).matches();}
    private static int percentile(List<Integer> values,double p){
        Collections.sort(values);
        return values.get((int)((values.size()-1)*p));
    }
    private static List<PdfSelection.Word> verseRun(List<PdfSelection.Word> margin){
        margin.sort(Comparator.comparingInt(word->word.box.centerY()));
        List<PdfSelection.Word> out=new ArrayList<>();
        for(int i=0;i<margin.size();){
            int j=i+1;
            while(j<margin.size()&&Integer.parseInt(margin.get(j).text)==Integer.parseInt(margin.get(j-1).text)+1)j++;
            if(j-i>=3&&Integer.parseInt(margin.get(j-1).text)<=176)out.addAll(margin.subList(i,j));
            i=j;
        }
        return out;
    }

    private static List<String> lines(List<PdfSelection.Word> words,int font,List<PdfSelection.Word> margin,HeadingSink sink){
        return lines(words,font,margin,sink,null);
    }

    static void headingRows(List<PdfSelection.Word> words,RowSink sink){
        if(words.isEmpty())return;
        List<Integer> heights=new ArrayList<>();
        for(PdfSelection.Word word:words)heights.add(word.box.height());
        lines(words,percentile(heights,.5),Collections.emptyList(),null,sink);
    }

    private static List<String> lines(List<PdfSelection.Word> words,int font,List<PdfSelection.Word> margin,
                                      HeadingSink sink,RowSink rows){
        words.sort(Comparator.comparingInt(w->w.box.centerY()));
        List<String> result=new ArrayList<>();
        int marker=0;
        for(int start=0;start<words.size();){
            int end=start+1;
            int y=words.get(start).box.centerY();
            while(end<words.size()&&words.get(end).box.centerY()-y<=font*.53)end++;
            List<PdfSelection.Word> row=words.subList(start,end);
            row.sort(Comparator.comparingInt(w->w.box.left));
            StringJoiner text=new StringJoiner(" ");
            for(PdfSelection.Word word:row)text.add(word.text);
            String line=text.toString();
            if(rows!=null)rows.found(line,y);
            int chapter=Chapters.scanChapterNumber(line);
            while(marker<margin.size()&&margin.get(marker).box.centerY()<y-font*.55)marker++;
            if(chapter>0){
                if(sink!=null)sink.found(chapter,y);
                line="\nCAP "+chapter+"\n";
            }
            else if(marker<margin.size()&&Math.abs(margin.get(marker).box.centerY()-y)<=font*.55){
                // Mark known marginal numbers separately from prose quantities.
                line=margin.get(marker++).text+". "+line;
            }
            result.add(line);
            start=end;
        }
        return result;
    }
}

package app.folio;
import java.util.*;
public final class ChaptersTest {
    static void check(boolean b,String label){if(!b)throw new AssertionError(label);}
    public static void main(String[] args){
        String sample="CONTENIDO\n\n1 El primer paso\n\n2 Una nueva vida\n\n";
        StringBuilder raw=new StringBuilder(sample);
        for(int i=0;i<50;i++)raw.append("Esta es una oración de prueba.\n\n");
        raw.append("1 El primer paso\n\nComienza la historia.\n\n2 Una nueva vida\n\nContinúa la historia.");
        List<String> parts=Passages.split(raw.toString());
        List<Chapters.Entry> index=Chapters.scan(raw.toString(),parts);
        check(index.size()==2,"deduplicate TOC");
        check(index.get(0).position>40&&parts.get(index.get(0).position).equals("1 El primer paso"),"jump to body");
        check(parts.get(index.get(1).position).equals("2 Una nueva vida"),"second chapter");
        String eng="Introduction\n\nWe begin here.\n\nChapter 1: The beginning\n\nThe story starts.\n\nChapter 2: The end\n\nIt ends.";
        check(Chapters.scan(eng,Passages.split(eng)).size()==3,"English headings");
        check(Chapters.scan("A normal sentence.",Passages.split("A normal sentence.")).isEmpty(),"no false plain text chapter");
        System.out.println("Chapter navigation tests passed");
    }
}

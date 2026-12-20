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
        StringBuilder book=new StringBuilder("CONTENIDO\n\n1 El sorprendente poder de los hábitos\n\n2 Una nueva vida\n\n");
        for(int i=0;i<45;i++)book.append("Texto de la introducción.\n\n");
        book.append("1 El sorprendente poder de los hábitos\n\nAquí empieza el capítulo.\n\n2 Una nueva vida\n\nAquí empieza el segundo.\n\n");
        for(int i=0;i<90;i++)book.append("Texto del libro.\n\n");
        book.append("21 Este párrafo está inspirado en una cita de Mr. Mircea\n\n23 Esta línea está inspirada en la siguiente cita de Arquíloco\n\n1 El sorprendente poder de los hábitos\n\n2 Una nueva vida\n\nNOTAS\n\n22 Jeanine Poggi, «Una cita»\n\n");
        List<String> lines=Passages.split(book.toString());
        List<Chapters.Entry> chapters=Chapters.scan(book.toString(),lines);
        check(chapters.size()==2,"references excluded");
        check(chapters.get(0).position>40&&chapters.get(0).position<70,"first chapter is not a footnote or back index");
        check(chapters.get(1).position<70,"second chapter is not a back index");
        String plain="Chapter 1: Start\n\nThe story starts.\n\nChapter 2: End\n\nThe story ends.\n\nChapter 1: Start\n\nA repeated reference.";
        check(Chapters.scan(plain,Passages.split(plain)).get(0).position==0,"later reference must not replace chapter");
        System.out.println("Chapter navigation tests passed");
    }
}

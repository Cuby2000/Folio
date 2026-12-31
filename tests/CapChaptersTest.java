package app.folio;
import java.util.*;
public final class CapChaptersTest {
    static void check(boolean b,String label){if(!b)throw new AssertionError(label);}
    public static void main(String[] args){
        String sample="CONTENIDO\n\n1 El primer paso\n\n2 Una nueva vida\n\n";
        StringBuilder raw=new StringBuilder(sample);
        for(int i=0;i<50;i++)raw.append("Esta es una oración de prueba.\n\n");
        raw.append("1 El primer paso\n\nComienza la historia.\n\n2 Una nueva vida\n\nContinúa la historia.");
        List<String> parts=Passages.split(raw.toString());
        List<CapChapters.Entry> index=CapChapters.scan(raw.toString(),parts);
        check(index.size()==2,"deduplicate TOC");
        check(index.get(0).position>40&&parts.get(index.get(0).position).equals("1 El primer paso"),"jump to body");
        check(parts.get(index.get(1).position).equals("2 Una nueva vida"),"second chapter");
        String eng="Introduction\n\nWe begin here.\n\nChapter 1: The beginning\n\nThe story starts.\n\nChapter 2: The end\n\nIt ends.";
        check(CapChapters.scan(eng,Passages.split(eng)).size()==3,"English headings");
        check(CapChapters.scan("A normal sentence.",Passages.split("A normal sentence.")).isEmpty(),"no false plain text chapter");
        StringBuilder book=new StringBuilder("CONTENIDO\n\n1 El sorprendente poder de los hábitos\n\n2 Una nueva vida\n\n");
        for(int i=0;i<45;i++)book.append("Texto de la introducción.\n\n");
        book.append("1 El sorprendente poder de los hábitos\n\nAquí empieza el capítulo.\n\n2 Una nueva vida\n\nAquí empieza el segundo.\n\n");
        for(int i=0;i<90;i++)book.append("Texto del libro.\n\n");
        book.append("21 Este párrafo está inspirado en una cita de Mr. Mircea\n\n23 Esta línea está inspirada en la siguiente cita de Arquíloco\n\n1 El sorprendente poder de los hábitos\n\n2 Una nueva vida\n\nNOTAS\n\n22 Jeanine Poggi, «Una cita»\n\n");
        List<String> lines=Passages.split(book.toString());
        List<CapChapters.Entry> chapters=CapChapters.scan(book.toString(),lines);
        check(chapters.size()==2,"references excluded");
        check(chapters.get(0).position>40&&chapters.get(0).position<70,"first chapter is not a footnote or back index");
        check(chapters.get(1).position<70,"second chapter is not a back index");
        String plain="Chapter 1: Start\n\nThe story starts.\n\nChapter 2: End\n\nThe story ends.\n\nChapter 1: Start\n\nA repeated reference.";
        check(CapChapters.scan(plain,Passages.split(plain)).get(0).position==0,"later reference must not replace chapter");
        String shortBook="Contents\n\nChapter 1\n\nChapter 2\n\nChapter 1: Home\n\nIt begins.\n\nChapter 2: Away\n\nThe end.";
        List<CapChapters.Entry> shortIndex=CapChapters.scan(shortBook,Passages.split(shortBook));
        check(shortIndex.size()==2&&shortIndex.get(0).position==3&&shortIndex.get(1).position==5,"compact TOC");
        String notes="Chapter 1: Opening\n\nOnce upon a time.\n\n3 See chapter one\n\n4 Smith, J. Research\n\nBibliography\n\n5 Some Book\n\n6 A Different Work";
        check(CapChapters.scan(notes,Passages.split(notes)).size()==1,"citations and bibliography");
        String messy="Contents\n\n1 First chapter title\n\n2 Second chapter title\n\n3 Third chapter title\n\n";
        for(int i=0;i<50;i++)messy+="Ordinary prose.\n\n";
        messy+="Introduction\n\nOpening prose.\n\n1 First chapter title\n\nSome prose.\n\n3 Richard Moore, Mastermind\n\n2 Second chapter title\n\nMore prose.\n\n3 Third chapter title\n\nClosing prose.\n\nAcknowledgments";
        List<CapChapters.Entry> clean=CapChapters.scan(messy,Passages.split(messy));
        check(clean.size()==5&&clean.get(0).title.equals("Introduction")&&clean.get(3).title.equals("3 Third chapter title"),"ordered chapters exclude inline citations");
        String gap="Contents\n\n1 First title\n\n2 Missing title\n\n3 Third title\n\n";
        for(int i=0;i<50;i++)gap+="Ordinary prose.\n\n";
        gap+="1 First title\n\nFirst chapter prose.\n\n3 Third title\n\nThird chapter prose.";
        List<CapChapters.Entry> gaps=CapChapters.scan(gap,Passages.split(gap));
        check(gaps.size()==2&&gaps.get(1).title.equals("3 Third title"),"missing chapter must not hide later verified chapters");
        String bible="C A P XIX\n\nA sentence.\n\nCAP XX\n\n20 Verse text without punctuation\n\nCAP XXI\n\nMore text.\n\nCAP I\n\nAnother book.";
        List<String> bibleParts=Passages.split(bible);
        List<CapChapters.Entry> bibleChapters=CapChapters.scan(bible,bibleParts);
        check(bibleChapters.size()==4,"Roman chapters and restarted book");
        check(bibleParts.get(bibleChapters.get(1).position).equals("CAP XX"),"chapter target");
        String columns="A paragraph mentions CAP XIX.\nLeft column ends here.    C A P X I X\nThe next verse.\n\n"
            +"parte a cortului, de cătră mnare. Și zăvorul 30\n\n"
            +"parte a lui Navuthe Israilteanul. Și fu deca 22\n\n"
            +"parte a rîului Eghipetului, și albinei, carea\n\n"
            +"20 Verse text without punctuation\n\nCAP.\tXX\n\n"
            +"C A P X X I    A verse in the other column.";
        List<String> columnParts=Passages.split(columns);
        List<CapChapters.Entry> columnChapters=CapChapters.scan(columns,columnParts);
        check(columnChapters.size()==3,"two-column headings replace verse fragments");
        check(columnChapters.get(0).position>0&&columnChapters.get(0).title.equals("C A P X I X"),"jump to heading after earlier mention");
        check(columnChapters.get(1).title.equals("CAP. XX"),"abbreviation across sentence boundary");
        String groupedBible="Facerea\n\nCAP I\n\nFirst verse.\n\nC A P II\n\nSecond verse.\n\n"
            +"Ieșirea\n\nCAP I\n\nAnother book.\n\nCAP II\n\nAnother verse.";
        List<String> groupedParts=Passages.split(groupedBible);
        List<CapChapters.Entry> grouped=CapChapters.scan(groupedBible,groupedParts);
        check(grouped.size()==4,"all CAP headings retained");
        check("Facerea".equals(grouped.get(0).book)&&"Facerea".equals(grouped.get(1).book),"first Bible book");
        check("Ieșirea".equals(grouped.get(2).book)&&"Ieșirea".equals(grouped.get(3).book),"restarted CAP belongs to second book");
        check(groupedParts.get(grouped.get(2).position).equals("CAP I"),"grouping preserves passage target");
        String groupedColumns="Genesis\n\nCAP I\n\nProse.    C A P I I\nMore prose.\n\nExodus\n\nCAP I\n\nText.";
        List<CapChapters.Entry> columnBooks=CapChapters.scan(groupedColumns,Passages.split(groupedColumns));
        check(columnBooks.size()==3&&"Genesis".equals(columnBooks.get(1).book)&&"Exodus".equals(columnBooks.get(2).book),"two-column CAP headings retain book association");
        String ambiguous="Genesis\n\nCAP I\n\nText.\n\nCAP II\n\nText.\n\nExodus\n\nLeviticus\n\nCAP I\n\nText.";
        List<CapChapters.Entry> ambiguousIndex=CapChapters.scan(ambiguous,Passages.split(ambiguous));
        check(ambiguousIndex.size()==3&&ambiguousIndex.get(0).book==null,"ambiguous headings do not invent a group");
        String uncertain="Facerea\n\nCAP I\n\nText.\n\nCAP II\n\nText.\n\nCAP I\n\nText.";
        List<CapChapters.Entry> fallback=CapChapters.scan(uncertain,Passages.split(uncertain));
        check(fallback.size()==3&&fallback.get(0).book==null,"unidentified book restart stays flat");
        check(columnChapters.get(0).book==null,"ordinary CAP list stays flat");
        System.out.println("Chapter navigation tests passed");
    }
}

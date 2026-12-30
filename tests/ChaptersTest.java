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
        String shortBook="Contents\n\nChapter 1\n\nChapter 2\n\nChapter 1: Home\n\nIt begins.\n\nChapter 2: Away\n\nThe end.";
        List<Chapters.Entry> shortIndex=Chapters.scan(shortBook,Passages.split(shortBook));
        check(shortIndex.size()==2&&shortIndex.get(0).position==3&&shortIndex.get(1).position==5,"compact TOC");
        String notes="Chapter 1: Opening\n\nOnce upon a time.\n\n3 See chapter one\n\n4 Smith, J. Research\n\nBibliography\n\n5 Some Book\n\n6 A Different Work";
        check(Chapters.scan(notes,Passages.split(notes)).size()==1,"citations and bibliography");
        String messy="Contents\n\n1 First chapter title\n\n2 Second chapter title\n\n3 Third chapter title\n\n";
        for(int i=0;i<50;i++)messy+="Ordinary prose.\n\n";
        messy+="Introduction\n\nOpening prose.\n\n1 First chapter title\n\nSome prose.\n\n3 Richard Moore, Mastermind\n\n2 Second chapter title\n\nMore prose.\n\n3 Third chapter title\n\nClosing prose.\n\nAcknowledgments";
        List<Chapters.Entry> clean=Chapters.scan(messy,Passages.split(messy));
        check(clean.size()==5&&clean.get(0).title.equals("Introduction")&&clean.get(3).title.equals("3 Third chapter title"),"ordered chapters exclude inline citations");
        String gap="Contents\n\n1 First title\n\n2 Missing title\n\n3 Third title\n\n";
        for(int i=0;i<50;i++)gap+="Ordinary prose.\n\n";
        gap+="1 First title\n\nFirst chapter prose.\n\n3 Third title\n\nThird chapter prose.";
        List<Chapters.Entry> gaps=Chapters.scan(gap,Passages.split(gap));
        check(gaps.size()==2&&gaps.get(1).title.equals("3 Third title"),"missing chapter must not hide later verified chapters");
        String unit="Unit I: Matter\n\nChapter 1 Atoms\n\n1.1 Structure\n\n1.1.1 Nucleus\n\nBody.\n\n1.2 Ions\n\nUnit II: Energy\n\nChapter 1 Heat";
        List<Chapters.Entry> tree=Chapters.scan(unit,Passages.split(unit));
        check(tree.size()==7&&tree.get(6).position==7,"preserve numbering resets");
        check(tree.get(0).level<tree.get(1).level&&tree.get(2).level<tree.get(3).level,"nested sections");
        String bible="Old Testament\n\nGenesis\n\nChapter 1\n\n1:1 In the beginning.\n\n1:2 And the earth.\n\n2:1 Next.\n\nExodus\n\nChapter 1\n\n1:1 These are the names.";
        List<Chapters.Entry> books=Chapters.scan(bible,Passages.split(bible));
        check(books.size()==5&&books.get(2).position==5&&books.get(4).position==7,"group verses and restart chapters");
        String verses="Juan 1:1 Palabras.\nJuan 1:2 Palabras.\nJuan 2:1 Palabras.\nHechos 1:1 Palabras.";
        check(Chapters.scan(verses,Passages.split(verses)).size()==5,"Spanish verse references");
        String shortText="1. First topic\n\nSome prose.\n\n2. Next topic\n\nMore prose.\n\n3. Last topic";
        check(Chapters.scan(shortText,Passages.split(shortText)).size()==3,"short numbered books");
        String toc="Contents\n\nChapter 1 ...... 3\n\n1.1 Theory .... 4\n\nChapter 1\n\n1.1 Theory";
        check(Chapters.scan(toc,Passages.split(toc)).size()==2,"skip dotted page references");
        String markdown="# Foundations\n\n## Geometry\n\n### Lines";
        check(Chapters.scan(markdown,Passages.split(markdown)).get(2).level==5,"Markdown nesting");
        String romans="I\n\nA long sentence.\n\nII\n\nMore text.";
        check(Chapters.scan(romans,Passages.split(romans)).size()==2,"standalone Roman chapters");
        String big="Chapter 1\n"+"x".repeat(760)+".\nChapter 2\n\nNext.";
        List<String> chunks=Passages.split(big);
        List<Chapters.Entry> wraps=Chapters.scan(big,chunks);
        check(wraps.size()==2&&chunks.get(wraps.get(1).position).contains("Chapter 2"),"long wrapped text offsets");
        String prose="Chapter 2 contains a much longer explanation.\n\nSection 3 discusses the next point.";
        check(Chapters.scan(prose,Passages.split(prose)).isEmpty(),"prose references");
        String old="BIBLIA\n\nCARTEA CEA DENTÎIU A LUI MOISI\n\nCAP I.\n\nÎntâia frază.\n\nCAP II\n\nAltă frază.\n\nCARTEA A DOUA A LUI\nMOISI\n\nCAP. I\n\nÎnceputul cărții.\n\nCAP II\n\nMai departe.";
        List<String> sentences=Passages.split(old);
        List<Chapters.Entry> romanian=Chapters.scan(old,sentences);
        check(romanian.size()==6,"historical Romanian book headings");
        check(romanian.get(0).bible&&romanian.get(3).level==2,"books are roots");
        check(romanian.get(4).title.equals("1")&&sentences.get(romanian.get(4).position).startsWith("CAP"),"chapter numbering restarts");
        check(Chapters.standaloneBibleHeading("CAP. XIV"),"format a standalone heading");
        String novel="Chapter 1\n\nJohn\n\nHe was tired.\n\nChapter 2\n\nMark was waiting.";
        check(!Chapters.scan(novel,Passages.split(novel)).get(0).bible,"character names alone do not identify a Bible");
        String fragments="BIBLIA\n\nEsdra (I\n\nCAP I\n\nIntroducerea acestei cărți.\n\na lui Iacov\n\nCAP I\n\nCuvinte din cuprins.\n\nFACEREA\n\nCAP I\n\nAici începe textul.\n\n2 Fa c erea CAP II i să săvîrșiră ceriul.\n\nIEȘIREA\n\nCAP I\n\nAcesta este începutul.\n\nI isus Navi\n\nCAP I\n\nÎncepe o nouă carte.\n\nIisus Navi\n\nCAP II\n\nCartea continuă aici.";
        List<Chapters.Entry> corrected=Chapters.scan(fragments,Passages.split(fragments));
        check(corrected.size()==8&&corrected.get(0).title.equals("Facerea"),"reject prefatory fragments before Genesis");
        check(corrected.get(5).title.equals("Iosua")&&corrected.get(7).title.equals("2"),"merge OCR aliases and retain both chapters");
        String romanOcr="FACEREA\n\nCAP XLIII\n\nCâteva cuvinte de început.\n\nCAP X LIV\n\nTextul capitolului.\n\nCAP XLV\n\nTextul continuă.\n\nIEȘIREA\n\nCAP I\n\nTextul cărții.";
        List<Chapters.Entry> repaired=Chapters.scan(romanOcr,Passages.split(romanOcr));
        check(repaired.size()==6&&repaired.get(2).title.equals("44")&&repaired.get(2).position==3,
            "spaced Roman heading keeps the complete number and position");
        String anchors="Biblia\n\nFa c erea\n\nCAP I\n\nTextul începe și continuă\nCAP II\nÎnceputul capitolului.\n\nCAP XLIX\n\nCitire înainte.\n\nCAP III\n\nAlt capitol din carte.\n\nIeșirea\n\nCAP I\n\nCartea începe.";
        List<String> anchorLines=Passages.split(anchors);
        List<Chapters.Entry> anchorsIndex=Chapters.scan(anchors,anchorLines);
        Chapters.Entry chapterTwo=anchorsIndex.get(2);
        check(chapterTwo.title.equals("2")&&chapterTwo.character>0&&anchorLines.get(chapterTwo.position).substring(chapterTwo.character).startsWith("CAP II"),
            "chapter jump anchors the heading inside a passage");
        check(anchorsIndex.get(3).title.equals("3"),"out-of-sequence OCR chapter excluded");
        String lastBooks="Biblia\n\nFacerea\n\nCAP I\n\nÎnceputul cărții.\n\nLuca\n\nCAP I\n\nTextul începe.\n\nIoan\n\nCAP I\n\nAlt început.\n\nApocalipsa\n\nCAP I\n\nTextul începe.\n\nIuda\n\nInvitație.\n\nApocalipsa\n\nCAP II\n\nContinuarea cărții.";
        List<Chapters.Entry> late=Chapters.scan(lastBooks,Passages.split(lastBooks));
        check(late.get(late.size()-3).title.equals("Apocalipsa")&&late.get(late.size()-1).title.equals("2"),
            "late books remain indexed and a repeated running title continues its chapter range");
        String firstChapter="Biblia\n\nC A P I\n\nTextul primei pagini.\n\nFacerea\n\nCAP II\n\nAici continuă cartea.\n\nC A P I V\n\nTextul continuă aici.";
        List<String> firstLines=Passages.split(firstChapter);
        List<Chapters.Entry> firstIndex=Chapters.scan(firstChapter,firstLines);
        check(firstIndex.size()==4&&firstIndex.get(1).title.equals("1")&&firstIndex.get(3).title.equals("4"),
            "ornate title and spaced CAP I/IV headings");
        check(firstLines.get(firstIndex.get(1).position).startsWith("C A P I"),"first chapter uses the observed heading");
        check(Chapters.scanChapterNumber("CAP |V")==4&&Chapters.scanChapterNumber("CAP IV mai multe")==0,
            "isolated OCR numerals only");
        String bucuresti="Biblia\n\nPreoția\n\nCAP I\n\nAici începe o carte.\n\n"+
            "A doua lege\n\nCAP I\n\nAici începe altă carte.\n\n"+
            "DE LA MATTHEI SFÎNTA EVANGHELIE CAP. I\n\nÎnceputul Evangheliei.\n\n"+
            "Evanghelia de la Marco\n\nCAP I\n\nÎnceputul altei Evanghelii.\n\n"+
            "CEA CĂTRĂ RÎMLEANI CARTE TRIMISĂ\n\nCAP I\n\nÎnceputul scrisorii.";
        List<String> bucurestiLines=Passages.split(bucuresti);
        List<Chapters.Entry> bucurestiIndex=Chapters.scan(bucuresti,bucurestiLines);
        check(bucurestiIndex.stream().filter(e->e.level==2).map(e->e.title).toList().equals(
            List.of("Leviticul","Deuteronomul","Matei","Marcu","Romani")),"1688 edition titles");
        for(Chapters.Entry entry:bucurestiIndex)
            if(entry.level==3)check(entry.title.equals("1")&&
                bucurestiLines.get(entry.position).substring(entry.character).startsWith("CAP"),"anchor each CAP I");
        String running="Biblia\n\nDe la Mathei\n\nCAP I\n\nÎnceputul cărții.\n\nCAP XXVIII\n\n"+
            "Sfârșitul cărții.\n\nCAP I\n\nÎnceputul altei cărți.\n\nDela Marco\n\nCAP II\n\nTextul continuă.";
        List<String> runningLines=Passages.split(running);
        List<Chapters.Entry> runningIndex=Chapters.scan(running,runningLines,Map.of(),i->i<8?1:2);
        check(runningIndex.size()==6&&runningIndex.get(3).title.equals("Marcu")&&runningIndex.get(4).position==6,
            "running title corroborates an unreadable opening on the preceding page");
        check(runningIndex.get(2).title.equals("28")&&runningIndex.get(5).title.equals("2"),
            "keep chapter ranges with their respective books");
        List<Chapters.Entry> fromImage=Chapters.scan(running,runningLines,Map.of(),i->i<6?1:i<8?2:3,Map.of(2,"Mark"));
        check(fromImage.get(4).position==6&&fromImage.get(4).title.equals("1"),"verified original-page title uses saved CAP I");
        System.out.println("Chapter navigation tests passed");
    }
}

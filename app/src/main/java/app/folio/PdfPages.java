package app.folio;

import com.tom_roush.pdfbox.contentstream.operator.Operator;
import com.tom_roush.pdfbox.cos.COSBase;
import com.tom_roush.pdfbox.cos.COSName;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.text.PDFTextStripper;
import java.io.*;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

/** Visit the page tree once. Do not decode image objects just to detect their presence. */
final class PdfPages extends PDFTextStripper {
    interface Scanner { List<String> lines(int pageIndex) throws IOException; }
    private final String name;
    private final Documents.Progress progress;
    private final Scanner scanner;
    private final StringBuilder result=new StringBuilder();
    private final StringWriter pageText=new StringWriter();
    private boolean image;
    private boolean columns;
    private PdfPageMap.Builder mapping;
    private int previousPage;
    private String previousText;
    private boolean previousColumns;

    private PdfPages(String name,Documents.Progress progress,Scanner scanner) throws IOException {
        this.name=name;
        this.progress=progress;
        this.scanner=scanner;
        setSortByPosition(true);
        setParagraphEnd("\n\n");
    }

    static String read(PDDocument doc,String name,Documents.Progress progress,Scanner scanner) throws IOException {
        return read(doc,name,progress,scanner,false);
    }
    static String read(PDDocument doc,String name,Documents.Progress progress,Scanner scanner,boolean columns) throws IOException {
        return read(doc,name,progress,scanner,columns,null);
    }
    static String read(PDDocument doc,String name,Documents.Progress progress,Scanner scanner,boolean columns,PdfPageMap.Builder mapping) throws IOException {
        PdfPages pages=new PdfPages(name,progress,scanner);
        pages.mapping=mapping;
        if(mapping!=null)mapping.reset(doc.getNumberOfPages());
        pages.columns=columns;
        try{
            pages.writeText(doc,pages.pageText);
            pages.flushPage();
        }finally{
            if(mapping!=null&&scanner instanceof PdfOcr){
                PdfOcr ocr=(PdfOcr)scanner;
                mapping.headings=ocr.headings;
                mapping.reviewPage=ocr.reviewPage;
            }
        }
        return Documents.normalizePdf(pages.result.toString());
    }

    @Override protected void processOperator(Operator op,List<COSBase> args) throws IOException {
        if(scanner!=null&&!image){
            if("BI".equals(op.getName()))image=true;
            else if("Do".equals(op.getName())&&!args.isEmpty()&&args.get(0) instanceof COSName&&getResources()!=null)
                image=getResources().isImageXObject((COSName)args.get(0));
        }
        super.processOperator(op,args);
    }

    @Override public void processPage(PDPage page) throws IOException {
        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
        int number=getCurrentPageNo(),count=document.getNumberOfPages();
        image=false;
        pageText.getBuffer().setLength(0);
        String text;
        try{
            super.processPage(page);
            text=pageText.toString();
        }catch(IOException|RuntimeException sortedFailed){
            // Preserve the unsorted fallback for PDFs with broken font/layout data.
            text=Documents.pdfPage(document,number,false);
        }
        boolean recoveredColumns=false;
        if(image||columns&&scanner!=null){
            boolean detailed=scanner instanceof PdfOcr&&((PdfOcr)scanner).detailed();
            String phase=detailed?Reader.tr("Detailed PDF scan","Escaneo detallado de PDF",
                "Scanare PDF detaliată","Numérisation PDF détaillée"):
                Reader.tr("Reading text in images","Leyendo texto en imágenes",
                    "Se citește textul din imagini","Lecture du texte des images");
            progress.update(name,1,phase+" · "+number+" / "+count,number-1,count);
            List<String> recognized=columns&&scanner instanceof PdfOcr?
                ((PdfOcr)scanner).lines(number-1,text.trim().isEmpty()):scanner.lines(number-1);
            if(columns){
                if(!recognized.isEmpty()){
                    text=String.join("\n",recognized);
                    recoveredColumns=true;
                }
            }else text=merge(text,recognized);
        }
        if(columns){
            if(previousColumns&&recoveredColumns&&previousPage+1==number){
                String[] pair=joinRunningTitle(previousText,text);
                previousText=pair[0];
                text=pair[1];
            }
            flushPage();
            previousPage=number;previousText=text;previousColumns=recoveredColumns;
        }else append(number,text);
        if(image||number==1||number==count||number%3==0)
            progress.update(name,1,"Extracting page "+number+" / "+count,number,count);
    }

    private void append(int page,String text) throws IOException {
        Documents.appendPdfPage(result,text);
        if(mapping!=null)mapping.add(page,text);
    }
    private void flushPage() throws IOException {
        if(previousText==null)return;
        append(previousPage,previousText);
        previousText=null;
    }
    static String[] joinRunningTitle(String left,String right){
        int leftEnd=left.indexOf('\n'),rightEnd=right.indexOf('\n');
        if(leftEnd<=0||rightEnd<=0)return new String[]{left,right};
        String first=left.substring(0,leftEnd).trim(),second=right.substring(0,rightEnd).trim();
        String title=first+" "+second;
        boolean sirach=Chapters.sirachFirstHalf(first)&&Chapters.sirachSecondHalf(second);
        boolean splitTitle=first.length()+second.length()<90&&title.matches("[\\p{L}\\p{M} ]+")&&
            !Chapters.bibleBookLabel(first)&&!Chapters.bibleBookLabel(second)&&Chapters.bibleBookLabel(title);
        if(!sirach&&!splitTitle)return new String[]{left,right};
        return new String[]{(sirach?Chapters.SIRACH_TITLE:title)+"\n"+left.substring(leftEnd),right.substring(rightEnd+1)};
    }

    private static final Pattern SEPARATORS=Pattern.compile("[^\\p{L}\\p{N}]+");
    private static String key(String s){
        return SEPARATORS.matcher(Normalizer.normalize(s,Normalizer.Form.NFKD)
            .toLowerCase(Locale.ROOT).replaceAll("\\p{M}+","")).replaceAll(" ").trim();
    }

    // OCR sees the rendered page, including the text layer. Keep the original spelling
    // and paragraph breaks, adding only new lines before moving to the next page.
    static String merge(String nativeText,List<String> recognized){
        if(recognized.isEmpty())return nativeText;
        String existing=" "+key(nativeText)+" ";
        StringBuilder additions=new StringBuilder();
        for(String line:recognized){
            String k=key(line);
            if(k.isEmpty()||existing.contains(" "+k+" "))continue;
            if(additions.length()>0)additions.append('\n');
            additions.append(line.trim());
        }
        if(additions.length()==0)return nativeText;
        return nativeText.trim().isEmpty()?additions.toString():nativeText.trim()+"\n\n"+additions;
    }
}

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
    private final File job;
    private final StringBuilder result=new StringBuilder();
    private final StringWriter pageText=new StringWriter();
    private boolean image;

    private PdfPages(String name,Documents.Progress progress,Scanner scanner,File job) throws IOException {
        this.name=name;
        this.progress=progress;
        this.scanner=scanner;
        this.job=job;
        setSortByPosition(true);
        setParagraphEnd("\n\n");
    }

    static String read(PDDocument doc,String name,Documents.Progress progress,Scanner scanner) throws IOException {
        return read(doc,name,progress,scanner,null);
    }
    static String read(PDDocument doc,String name,Documents.Progress progress,Scanner scanner,File job) throws IOException {
        PdfPages pages=new PdfPages(name,progress,scanner,job);
        pages.writeText(doc,pages.pageText);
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
        progress.update(name,1,"Extracting page "+number+" / "+count,number-1,count);
        File checkpoint=job==null?null:new File(job,"pdfbox-"+number);
        if(checkpoint!=null&&checkpoint.isFile()){
            Documents.appendPdfPage(result,ImportCheckpoint.read(checkpoint));return;
        }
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
        if(image){
            progress.update(name,1,Reader.tr("Reading text in images","Leyendo texto en imágenes",
                "Se citește textul din imagini","Lecture du texte des images")+" · "+number+" / "+count,number-1,count);
            text=merge(text,scanner.lines(number-1));
        }
        Documents.appendPdfPage(result,text);
        if(checkpoint!=null)ImportCheckpoint.write(checkpoint,text);
        if(image||number==1||number==count||number%3==0)
            progress.update(name,1,"Extracting page "+number+" / "+count,number,count);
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

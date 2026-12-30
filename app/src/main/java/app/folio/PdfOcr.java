package app.folio;

import android.graphics.*;
import android.content.Context;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.io.*;
import java.util.*;
import java.util.concurrent.ExecutionException;

/** One local, bundled Latin recognizer per import. Called only after the permission check. */
final class PdfOcr implements PdfPages.Scanner,AutoCloseable {
    static final String KEY="pdf.imageText";
    static final String DETAILED_KEY="pdf.detailedImport";
    private final File file;
    private final boolean columns;
    private final boolean detailed;
    private final Context context;
    private final String language;
    final List<PdfScanIndex.Heading> headings=new ArrayList<>();
    int reviewPage=-1;
    private PdfRenderer renderer;
    private TextRecognizer recognizer;
    private int failures;

    PdfOcr(File file){this(file,false);}
    PdfOcr(File file,boolean columns){this(file,columns,null,"");}
    PdfOcr(File file,boolean columns,Context detailedContext,String language){
        this.file=file;this.columns=columns;this.context=detailedContext;
        this.detailed=detailedContext!=null;this.language=language;
    }

    boolean detailed(){return detailed;}

    static double scale(int width,int height){
        // Bound the ARGB buffer to 12 MiB and the longest side to 2560 pixels.
        return Math.min(3.0,Math.min(2560.0/Math.max(width,height),
            Math.sqrt(3145728.0/((double)width*height))));
    }
    private Bitmap render(int index,RectF region) throws IOException {
        if(renderer==null){
            ParcelFileDescriptor fd=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY);
            try{renderer=new PdfRenderer(fd);}
            catch(IOException|RuntimeException error){fd.close();throw error;}
        }
        try(PdfRenderer.Page page=renderer.openPage(index)){
            float width=page.getWidth(),height=page.getHeight();
            float left=0,top=0;
            if(region!=null){
                left=width*region.left;top=height*region.top;
                width*=region.width();height*=region.height();
            }
            double factor=region==null?scale(page.getWidth(),page.getHeight()):
                Math.min(6,Math.min(3600/Math.max(width,height),Math.sqrt(3145728.0/(width*height))));
            Bitmap b=Bitmap.createBitmap(Math.max(1,(int)(width*factor)),
                Math.max(1,(int)(height*factor)),Bitmap.Config.ARGB_8888);
            android.graphics.Matrix transform=null;
            if(region!=null){
                transform=new android.graphics.Matrix();
                transform.setScale((float)factor,(float)factor);
                transform.postTranslate((float)(-left*factor),(float)(-top*factor));
            }
            b.eraseColor(Color.WHITE);
            try{page.render(b,null,transform,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);return b;}
            catch(RuntimeException error){b.recycle();throw error;}
        }
    }

    @Override public List<String> lines(int index) throws IOException {return lines(index,false);}
    List<String> lines(int index,boolean usePlainFallback) throws IOException {
        Bitmap bitmap=null;
        try{
            if(recognizer==null)recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
            bitmap=render(index,null);
            Text text=Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap,0)));
            int width=bitmap.getWidth(),height=bitmap.getHeight();
            bitmap.recycle();bitmap=null;
            if(columns){
                List<PdfSelection.Word> words=PdfSelection.words(text);
                if(detailed)words=improve(index,words,width,height);
                List<String> ordered=PdfColumns.read(words,width,height,detailed?
                    (n,y)->remember(n,index,y/(float)height):null);
                if(!ordered.isEmpty())return ordered;
                if(!usePlainFallback)return Collections.emptyList();
            }
            List<String> lines=new ArrayList<>();
            for(Text.TextBlock block:text.getTextBlocks())
                for(Text.Line line:block.getLines())lines.add(line.getText());
            return lines;
        }catch(InterruptedException e){
            // ML Kit may still own this bitmap until its task completes.
            bitmap=null;
            Thread.currentThread().interrupt();
            throw new InterruptedIOException();
        }catch(ExecutionException|IOException|RuntimeException|LinkageError e){
            failures++;
            android.util.Log.w("Folio","Image recognition failed on page "+(index+1),e);
            return Collections.emptyList();
        }finally{if(bitmap!=null)bitmap.recycle();}
    }

    private List<PdfSelection.Word> improve(int page,List<PdfSelection.Word> words,int width,int height)
        throws InterruptedException {
        List<PdfSelection.Word> body=new ArrayList<>();
        List<Integer> heights=new ArrayList<>();
        for(PdfSelection.Word word:words)if(word.box.centerY()>height*.085&&word.box.centerY()<height*.94&&
            !word.text.matches("\\d+")){
            body.add(word);heights.add(word.box.height());
        }
        Collections.sort(heights);
        int font=heights.isEmpty()?12:heights.get(heights.size()/2);
        int gutter=PdfColumns.gutter(body,width,font);
        int split=gutter<0?width/2:gutter;

        // Retry the heading regions independently, even when the page couldn't
        // be reflowed reliably, so Original PDF remains a valid destination.
        for(Rect region:PdfScanRepair.headingCrops(words,width,height,split)){
            List<PdfSelection.Word> retry=crop(page,region,width,height);
            List<PdfSelection.Word> row=new ArrayList<>();
            for(PdfSelection.Word word:retry)
                if(Math.abs(word.box.centerY()-region.centerY())<=font*.65)row.add(word);
            row.sort(Comparator.comparingInt(word->word.box.left));
            StringJoiner line=new StringJoiner(" ");
            for(PdfSelection.Word word:row)line.add(word.text);
            int number=Chapters.scanChapterNumber(line.toString());
            if(number>0){
                remember(number,page,region.centerY()/(float)height);
                int left=row.get(0).box.left,right=row.get(row.size()-1).box.right;
                Rect box=new Rect(left,region.centerY()-font/2,right,region.centerY()+font/2);
                List<PdfSelection.Word> repaired=new ArrayList<>();
                for(PdfSelection.Word word:words)
                    if(!(Math.abs(word.box.centerY()-box.centerY())<=font*.55&&
                        word.box.right>=box.left&&word.box.left<box.right))repaired.add(word);
                repaired.add(new PdfSelection.Word(box,"CAP "+number,0));
                words=repaired;
            }
        }
        if(gutter<0){
            if(reviewPage<0)reviewPage=page;
            return words;
        }
        // Only accept text changes for which a second image reading shows a
        // missing initial in the same location. Keep other OCR readings intact.
        for(Rect area:new Rect[]{new Rect(0,0,gutter,height),new Rect(gutter,0,width,height)}){
            List<PdfSelection.Word> detail=crop(page,area,width,height);
            for(Rect start:PdfScanRepair.initialCrops(words,area,font))
                detail.addAll(crop(page,start,width,height));
            words=PdfScanRepair.reconcile(words,detail,area);
        }
        if(reviewPage<0){
            for(Rect start:PdfScanRepair.initialCrops(words,new Rect(0,0,width,height),font)){
                for(PdfSelection.Word word:words)if(start.contains(word.box.centerX(),word.box.centerY())&&
                    word.text.matches("\\p{Ll}[\\p{L}]{2,10}")){
                    // Dictionaries can flag an uncertain reading, never supply a replacement.
                    if(!DictionaryPack.installed(context,language)||DictionaryPack.lookup(context,language,word.text)==null)
                        reviewPage=page;
                    break;
                }
                if(reviewPage>=0)break;
            }
        }
        return words;
    }

    private void remember(int number,int page,float y){
        if(headings.size()>=50_000)return;
        for(int i=headings.size()-1;i>=0;i--){
            PdfScanIndex.Heading hit=headings.get(i);
            if(hit.page!=page)break;
            if(hit.number==number&&Math.abs(y-hit.top)<.025f)return;
        }
        headings.add(new PdfScanIndex.Heading(number,page,y));
    }

    private List<PdfSelection.Word> crop(int page,Rect area,int width,int height) throws InterruptedException {
        Bitmap part=null;
        try{
            part=render(page,new RectF(area.left/(float)width,area.top/(float)height,
                area.right/(float)width,area.bottom/(float)height));
            Text detail=Tasks.await(recognizer.process(InputImage.fromBitmap(part,0)));
            List<PdfSelection.Word> words=new ArrayList<>();
            float x=area.width()/(float)part.getWidth(),y=area.height()/(float)part.getHeight();
            for(PdfSelection.Word word:PdfSelection.words(detail)){
                Rect b=word.box;
                words.add(new PdfSelection.Word(new Rect(area.left+Math.round(x*b.left),area.top+Math.round(y*b.top),
                    area.left+Math.round(x*b.right),area.top+Math.round(y*b.bottom)),word.text,word.line));
            }
            return words;
        }catch(InterruptedException error){part=null;throw error;}
        catch(IOException|ExecutionException|RuntimeException|LinkageError error){
            if(reviewPage<0)reviewPage=page;
            return new ArrayList<>();
        }finally{if(part!=null)part.recycle();}
    }

    @Override public void close(){
        if(renderer!=null)renderer.close();
        if(recognizer!=null)recognizer.close();
        if(failures!=0)Ui.notifyUser(Reader.tr("Pages where image recognition failed",
            "Páginas con errores de reconocimiento","Pagini cu erori de recunoaștere",
            "Pages avec échec de reconnaissance")+" · "+failures);
    }
}

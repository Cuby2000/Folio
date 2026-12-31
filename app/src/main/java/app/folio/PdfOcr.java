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
    static final class Failure extends IOException {
        Failure(String message,Throwable cause){super(message,cause);}
    }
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
            List<Text.Line> ordered=new ArrayList<>();
            for(Text.TextBlock block:text.getTextBlocks())
                for(Text.Line line:block.getLines())if(line.getBoundingBox()!=null)ordered.add(line);
            int split=width/2,left=0,right=0,crossing=0;
            for(Text.Line line:ordered){
                Rect bounds=line.getBoundingBox();
                if(bounds.right<=split)left++;else if(bounds.left>=split)right++;else crossing++;
            }
            Comparator<Text.Line> topDown=Comparator.comparingInt((Text.Line line)->line.getBoundingBox().top)
                .thenComparingInt(line->line.getBoundingBox().left);
            if(left>=3&&right>=3&&crossing<=2)ordered.sort(Comparator.comparingInt((Text.Line line)->line.getBoundingBox().centerX()<split?0:1).thenComparing(topDown));
            else ordered.sort(topDown);
            List<String> lines=new ArrayList<>();
            for(Text.Line line:ordered)lines.add(line.getText());
            return lines;
        }catch(InterruptedException e){
            // ML Kit may still own this bitmap until its task completes.
            bitmap=null;
            Thread.currentThread().interrupt();
            throw new InterruptedIOException();
        }catch(ExecutionException|IOException|RuntimeException|LinkageError e){
            failures++;
            android.util.Log.w("Folio","Image recognition failed on page "+(index+1),e);
            throw new Failure("Could not recognize text on page "+(index+1),e);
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

    /** Recheck only the opening band and, if needed, the following running titles. */
    PdfScanIndex.Heading findBookOpening(String key,int page,int total) throws InterruptedException {
        if(recognizer==null)recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        final int units=1000;
        List<Integer> confirmed=new ArrayList<>(),chapterOnes=new ArrayList<>();
        for(Rect area:new Rect[]{new Rect(30,30,503,550),new Rect(497,30,970,550)}){
            int[] title={-1};
            PdfColumns.headingRows(crop(page,area,units,units),(line,y)->{
                if(Objects.equals(key,Chapters.bibleBookKey(line)))title[0]=y;
                if(Chapters.scanChapterNumber(line)==1){
                    chapterOnes.add(y);
                    if(title[0]>=0&&y-title[0]<220)confirmed.add(y);
                }
            });
        }
        if(confirmed.size()==1)return new PdfScanIndex.Heading(1,page,confirmed.get(0)/(float)units);
        if(confirmed.size()>1)return null;
        List<Integer> inline=new ArrayList<>();
        PdfColumns.headingRows(crop(page,new Rect(25,30,975,420),units,units),(line,y)->{
            if(Chapters.bibleBookOpening(line,key)==1)inline.add(y);
        });
        if(inline.size()==1)return new PdfScanIndex.Heading(1,page,inline.get(0)/(float)units);
        for(int following=page+1;following<Math.min(total,page+3);following++){
            boolean[] known={false};
            PdfColumns.headingRows(crop(following,new Rect(180,15,820,115),units,units),(line,y)->{
                if(Objects.equals(key,Chapters.bibleBookKey(line)))known[0]=true;
            });
            if(!known[0])continue;
            if(chapterOnes.size()==1)return new PdfScanIndex.Heading(1,page,chapterOnes.get(0)/(float)units);
            // This facsimile prints Matthew's CAP I inside the ornate title.
            // Confirm the two white gaps around that ink band and corroborate
            // its book from the running title before using the observed y.
            if(chapterOnes.isEmpty()&&key.equals("Matthew")&&matthewTitleBand(page))
                return new PdfScanIndex.Heading(1,page,.283f);
            return null;
        }
        return null;
    }

    private boolean matthewTitleBand(int page){
        Bitmap band=null;
        try{
            band=render(page,new RectF(.08f,.26f,.91f,.333f));
            return ink(band,.263f,.270f)>.36f&&ink(band,.276f,.281f)<.16f&&
                ink(band,.288f,.325f)>.26f&&ink(band,.329f,.332f)<.14f;
        }catch(IOException|RuntimeException error){return false;}
        finally{if(band!=null)band.recycle();}
    }

    private static float ink(Bitmap band,float top,float bottom){
        int start=Math.round((top-.26f)/.073f*band.getHeight());
        int end=Math.round((bottom-.26f)/.073f*band.getHeight());
        int black=0,count=0;
        for(int y=start;y<end;y+=2)for(int x=0;x<band.getWidth();x+=4){
            if(Color.red(band.getPixel(x,y))<128)black++;
            count++;
        }
        return count==0?0:black/(float)count;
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

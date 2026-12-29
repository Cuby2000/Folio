package app.folio;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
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
    private final File file;
    private PdfRenderer renderer;
    private TextRecognizer recognizer;
    private int failures;

    PdfOcr(File file){this.file=file;}

    static double scale(int width,int height){
        // Bound the ARGB buffer to 12 MiB and the longest side to 2560 pixels.
        return Math.min(3.0,Math.min(2560.0/Math.max(width,height),
            Math.sqrt(3145728.0/((double)width*height))));
    }
    private Bitmap render(int index) throws IOException {
        if(renderer==null){
            ParcelFileDescriptor fd=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY);
            try{renderer=new PdfRenderer(fd);}
            catch(IOException|RuntimeException error){fd.close();throw error;}
        }
        try(PdfRenderer.Page page=renderer.openPage(index)){
            double factor=scale(page.getWidth(),page.getHeight());
            Bitmap b=Bitmap.createBitmap(Math.max(1,(int)(page.getWidth()*factor)),
                Math.max(1,(int)(page.getHeight()*factor)),Bitmap.Config.ARGB_8888);
            b.eraseColor(Color.WHITE);
            try{page.render(b,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);return b;}
            catch(RuntimeException error){b.recycle();throw error;}
        }
    }

    @Override public List<String> lines(int index) throws IOException {
        Bitmap bitmap=null;
        try{
            if(recognizer==null)recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
            bitmap=render(index);
            Text text=Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap,0)));
            List<Text.Line> ordered=new ArrayList<>();
            for(Text.TextBlock block:text.getTextBlocks())
                for(Text.Line line:block.getLines())if(line.getBoundingBox()!=null)ordered.add(line);
            int split=bitmap.getWidth()/2,left=0,right=0,crossing=0;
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

    @Override public void close(){
        if(renderer!=null)renderer.close();
        if(recognizer!=null)recognizer.close();
        if(failures!=0)Ui.notifyUser(Reader.tr("Pages where image recognition failed",
            "Páginas con errores de reconocimiento","Pagini cu erori de recunoaștere",
            "Pages avec échec de reconnaissance")+" · "+failures);
    }
}

package app.folio;

import android.graphics.Bitmap;
import android.graphics.Color;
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
    private final File file;
    private final boolean columns;
    private PdfRenderer renderer;
    private TextRecognizer recognizer;
    private int failures;

    PdfOcr(File file){this(file,false);}
    PdfOcr(File file,boolean columns){this.file=file;this.columns=columns;}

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

    @Override public List<String> lines(int index) throws IOException {return lines(index,false);}
    List<String> lines(int index,boolean usePlainFallback) throws IOException {
        Bitmap bitmap=null;
        try{
            if(recognizer==null)recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
            bitmap=render(index);
            Text text=Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap,0)));
            if(columns){
                List<String> ordered=PdfColumns.read(PdfSelection.words(text),bitmap.getWidth(),bitmap.getHeight());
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

    @Override public void close(){
        if(renderer!=null)renderer.close();
        if(recognizer!=null)recognizer.close();
        if(failures!=0)Ui.notifyUser(Reader.tr("Pages where image recognition failed",
            "Páginas con errores de reconocimiento","Pagini cu erori de recunoaștere",
            "Pages avec échec de reconnaissance")+" · "+failures);
    }
}

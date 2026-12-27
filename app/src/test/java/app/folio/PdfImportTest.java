package app.folio;

import android.graphics.Bitmap;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.*;
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font;
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory;
import java.io.*;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class PdfImportTest {
    @Before public void init(){PDFBoxResourceLoader.init(RuntimeEnvironment.getApplication());}

    /** Exercise the real byte counter without allocating a gigabyte in the test VM. */
    private long copy(long bytes,boolean pdf) throws IOException {
        InputStream source=new InputStream(){
            long left=bytes;
            public int read(){throw new AssertionError();}
            public int read(byte[] b,int offset,int count){
                if(left==0)return -1;
                if(left==bytes&&pdf)System.arraycopy(new byte[]{37,80,68,70,45},0,b,offset,5);
                int n=(int)Math.min(left,count);
                left-=n;
                return n;
            }
        };
        long[] written={0};
        OutputStream sink=new OutputStream(){
            public void write(int value){throw new AssertionError();}
            public void write(byte[] b,int off,int n){written[0]+=n;}
        };
        assertEquals(pdf,Documents.copyImport(source,sink,-1,false,"unknown",Documents.SILENT));
        return written[0];
    }

    @Test public void limits() throws Exception {
        long gb=1073741824L;
        assertEquals(gb,copy(gb,true));
        assertThrows(IOException.class,()->copy(gb+1,true));
        assertThrows(IOException.class,()->Documents.checkSize(gb+1,true));
        assertEquals(104857600L,copy(104857600L,false));
        assertThrows(IOException.class,()->copy(104857601L,false));
    }

    private void page(PDDocument doc,String text,boolean image) throws IOException {
        PDPage page=new PDPage();
        doc.addPage(page);
        try(PDPageContentStream out=new PDPageContentStream(doc,page)){
            if(text!=null){
                out.beginText();
                out.setFont(PDType1Font.HELVETICA,14);
                out.newLineAtOffset(50,700);
                out.showText(text);
                out.endText();
            }
            if(image){
                Bitmap b=Bitmap.createBitmap(10,10,Bitmap.Config.ARGB_8888);
                out.drawImage(LosslessFactory.createFromImage(doc,b),25,350,100,100);
                b.recycle();
            }
        }
    }

    @Test public void onlyImagesGoToRecognizer() throws Exception {
        try(PDDocument doc=new PDDocument()){
            page(doc,"Opening page",false);
            page(doc,"A printed heading",true);
            page(doc,null,true);
            page(doc,"Last page",false);
            List<Integer> scanned=new ArrayList<>();
            String text=PdfPages.read(doc,"sample",Documents.SILENT,index->{
                scanned.add(index);
                return index==1?Arrays.asList("A printed heading","Chart title"):Collections.singletonList("Scanned paragraph");
            });
            assertEquals(Arrays.asList(1,2),scanned);
            assertEquals("Opening page A printed heading Chart title Scanned paragraph Last page",text.trim().replaceAll("\\s+"," "));
            assertEquals("Opening page A printed heading Last page",Documents.pdfBoxText(doc).trim().replaceAll("\\s+"," "));
        }
    }

    @Test public void dedupAndMemoryBounds(){
        String text="El árbol.\nUn nuevo día.";
        assertEquals(text+"\n\nUna foto",PdfPages.merge(text,Arrays.asList("EL ARBOL","Un nuevo día","Una foto")));
        assertEquals("Hello\nHello",PdfPages.merge("",Arrays.asList("Hello","Hello")));
        assertEquals("scatter\n\ncat",PdfPages.merge("scatter",Collections.singletonList("cat")));
        for(int w:new int[]{10,600,10000,50000}){
            double factor=PdfOcr.scale(w,3000);
            assertTrue((int)(w*factor)*(long)(3000*factor)<=3145728);
            assertTrue(Math.max(w,3000)*factor<=2560.01);
        }
    }
}

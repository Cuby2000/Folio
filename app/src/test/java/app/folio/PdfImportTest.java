package app.folio;

import android.graphics.Bitmap;
import android.graphics.Rect;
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

    @Test public void resumedPagesRebuildPageMapAndKeepFollowingPages() throws Exception {
        android.content.Context context=RuntimeEnvironment.getApplication();
        File job=new File(context.getCacheDir(),"resumed-pdf-fixture");
        assertTrue(job.isDirectory()||job.mkdirs());
        try(PDDocument document=new PDDocument()){
            for(String text:Arrays.asList("First original page.","Second original page.")){
                PDPage page=new PDPage();document.addPage(page);
                try(PDPageContentStream out=new PDPageContentStream(document,page)){
                    out.beginText();out.setFont(PDType1Font.HELVETICA,12);out.newLineAtOffset(60,700);
                    out.showText(text);out.endText();
                }
            }
            File saved=new File(job,"pdfbox-v2-columns-text-1");
            ImportCheckpoint.write(new File(saved.getPath()+".meta"),"false\n");
            ImportCheckpoint.write(saved,"First restored page.");
            PdfPageMap.Builder mapping=new PdfPageMap.Builder();
            String result=PdfPages.read(document,"fixture",Documents.SILENT,null,true,mapping,job);
            assertTrue(result.contains("First restored page."));
            assertTrue(result.contains("Second original page."));
            assertFalse(result.contains("First original page."));
            List<String> lines=Passages.split(result);
            mapping.save(context,"resume-map-fixture");
            PdfPageMap pages=PdfPageMap.load(context,"resume-map-fixture",lines.size());
            assertEquals(2,pages.total);
            assertEquals(1,pages.at(0));
            assertEquals(2,pages.at(1));
            assertTrue(new File(job,"pdfbox-v2-columns-text-2").isFile());
        }finally{
            context.deleteFile("pdfpages-resume-map-fixture");
            ImportCheckpoint.remove(job);
        }
    }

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

    // A real PDF with its page content and xref beyond 32-bit offsets. Sparse
    // storage keeps this fixture small. No multi-gigabyte allocation or download.
    @Test public void largePdfOffsets() throws Exception {
        File file=File.createTempFile("large-offset",".pdf");
        try{
            try(RandomAccessFile out=new RandomAccessFile(file,"rw")){
                out.writeBytes("%PDF-1.4\n");
                long[] offsets=new long[6];
                String[] objects={
                    "<< /Type /Catalog /Pages 2 0 R >>",
                    "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
                    "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>",
                    "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>"
                };
                for(int i=1;i<=4;i++){
                    offsets[i]=out.getFilePointer();
                    out.writeBytes(i+" 0 obj\n"+objects[i-1]+"\nendobj\n");
                }
                out.seek((1L<<32)+1024);
                offsets[5]=out.getFilePointer();
                String stream="BT /F1 14 Tf 50 700 Td (Large PDF) Tj ET\n";
                out.writeBytes("5 0 obj\n<< /Length "+stream.length()+" >>\nstream\n"+stream+"endstream\nendobj\n");
                long xref=out.getFilePointer();
                out.writeBytes("xref\n0 6\n0000000000 65535 f \n");
                for(int i=1;i<=5;i++)out.writeBytes(String.format(Locale.ROOT,"%010d 00000 n \n",offsets[i]));
                out.writeBytes("trailer\n<< /Size 6 /Root 1 0 R >>\nstartxref\n"+xref+"\n%%EOF\n");
            }
            assertEquals("Large PDF",Documents.pdf(RuntimeEnvironment.getApplication(),file).trim());
        }finally{file.delete();}
    }

    @Test public void limits() throws Exception {
        long gb=1073741824L;
        assertEquals(gb,copy(gb,true));
        assertEquals(5*gb+1,copy(5*gb+1,true));
        Documents.checkSize(Long.MAX_VALUE,true);
        assertFalse(Documents.fits(Long.MAX_VALUE,Long.MAX_VALUE));
        assertTrue(Documents.fits(5*gb,6*gb));
        assertFalse(Documents.fits(5*gb,5*gb));
        assertEquals(104857600L,copy(104857600L,false));
        assertThrows(IOException.class,()->copy(104857601L,false));
    }

    @Test public void unknownLengthStopsBeforeExhaustingStorage(){
        InputStream source=new InputStream(){
            public int read(){return 0;}
            public int read(byte[] b,int off,int length){return length;}
        };
        long[] written={0};
        OutputStream sink=new OutputStream(){
            public void write(int b){throw new AssertionError();}
            public void write(byte[] b,int off,int count){written[0]+=count;}
        };
        assertThrows(IOException.class,()->Documents.copyImport(source,sink,-1,true,"scan",Documents.SILENT,
            ()->written[0]==0?100_000_000L:32_000_000L));
        assertTrue(written[0]>=8*1024*1024&&written[0]<9*1024*1024);
    }

    @Test public void tapMapsFromLetterboxedPageToOcrBox(){
        PdfSelection image=new PdfSelection(RuntimeEnvironment.getApplication());
        Bitmap bitmap=Bitmap.createBitmap(400,400,Bitmap.Config.ARGB_8888);
        bitmap.setDensity(Bitmap.DENSITY_NONE);
        image.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        image.setImageBitmap(bitmap);
        image.layout(0,0,200,300);
        image.setWords(Collections.singletonList(new PdfSelection.Word(new Rect(80,80,120,120),"Label",1)));
        // Half scale, 50 pixels of top padding. Bitmap center (100,100) is (50,100).
        for(int action:new int[]{android.view.MotionEvent.ACTION_DOWN,android.view.MotionEvent.ACTION_UP}){
            android.view.MotionEvent event=android.view.MotionEvent.obtain(0,1,action,50,100,0);
            assertTrue(image.onTouchEvent(event));event.recycle();
        }
        assertEquals("Label",image.selectedText());
        image.setWords(Collections.emptyList());
        assertFalse(image.selected());
        assertEquals("",image.allText());
    }

    @Test public void originalPageNumbersSkipBlankPages() throws Exception {
        android.content.Context context=RuntimeEnvironment.getApplication();
        PdfPageMap.Builder mapping=new PdfPageMap.Builder();
        try(PDDocument doc=new PDDocument()){
            page(doc,"First page.",false);
            page(doc,null,false);
            page(doc,"Third page.",false);
            page(doc,null,false);
            String text=PdfPages.read(doc,"sample",Documents.SILENT,null,false,mapping);
            int sentences=Passages.split(text).size();
            mapping.save(context,"fixture");
            PdfPageMap pages=PdfPageMap.load(context,"fixture",sentences);
            assertEquals(4,pages.total);
            assertEquals(1,pages.at(0));
            assertEquals(3,pages.at(1));
            assertEquals(0,PdfPageMap.load(context,"fixture",sentences+1).total);
        }finally{context.deleteFile("pdfpages-fixture");}
    }

    @Test public void detailedScanRestoresOnlyImageSupportedInitials() {
        List<PdfSelection.Word> initial=Arrays.asList(
            new PdfSelection.Word(new Rect(22,10,72,25),"ară",1),
            new PdfSelection.Word(new Rect(85,10,165,25),"pămîntului",1),
            new PdfSelection.Word(new Rect(170,10,185,25),"40",1));
        List<PdfSelection.Word> detail=Arrays.asList(
            new PdfSelection.Word(new Rect(10,10,72,25),"Iară",1),
            new PdfSelection.Word(new Rect(85,10,165,25),"pământului",1),
            new PdfSelection.Word(new Rect(170,10,185,25),"4",1));
        List<PdfSelection.Word> result=PdfScanRepair.reconcile(initial,detail,new Rect(0,0,200,100));
        assertEquals("Iară",result.get(0).text);
        assertEquals("pămîntului",result.get(1).text);
        assertEquals("40",result.get(2).text);
        assertEquals("pămîntului și 40",Documents.normalizePdf("pămîn-\ntului și 40"));
    }

    @Test public void verifiedMissingChapterUsesOriginalPdfAndAmbiguousEvidenceDoesNot() {
        android.content.Context context=RuntimeEnvironment.getApplication();
        PdfPageMap.Builder mapping=new PdfPageMap.Builder();
        mapping.reset(5);
        for(int i=1;i<=5;i++)mapping.add(i,"Text.");
        mapping.save(context,"gap-fixture");
        try{
            PdfPageMap pages=PdfPageMap.load(context,"gap-fixture",5);
            List<Chapters.Entry> entries=Arrays.asList(new Chapters.Entry(0,"Facerea",2,true),
                new Chapters.Entry(2,"3",3,true),new Chapters.Entry(4,"5",3,true));
            PdfScanIndex.Heading valid=new PdfScanIndex.Heading(4,3,.35f);
            List<Chapters.Entry> repaired=PdfScanIndex.apply(entries,pages,Collections.singletonList(valid));
            assertEquals(4,repaired.size());
            assertEquals("4",repaired.get(2).title);
            assertEquals(-1,repaired.get(2).position);
            assertEquals(3,repaired.get(2).pdfPage);
            assertEquals(.35f,repaired.get(2).pdfTop,.001f);
            assertEquals(3,PdfScanIndex.apply(entries,pages,Arrays.asList(valid,
                new PdfScanIndex.Heading(4,3,.7f))).size());
        }finally{context.deleteFile("pdfpages-gap-fixture");}
    }

    @Test public void recoveredBookOpensAtTheVerifiedOriginalPageAndIsNotDuplicated() {
        android.content.Context context=RuntimeEnvironment.getApplication();
        PdfPageMap.Builder mapping=new PdfPageMap.Builder();
        mapping.reset(5);
        for(int i=1;i<=5;i++)mapping.add(i,"Text.");
        mapping.save(context,"book-opening-fixture");
        try{
            PdfPageMap pages=PdfPageMap.load(context,"book-opening-fixture",5);
            List<Chapters.Entry> entries=Arrays.asList(new Chapters.Entry(0,"Facerea",2,true),
                new Chapters.Entry(0,"1",3,true),new Chapters.Entry(4,"Numerile",2,true),
                new Chapters.Entry(4,"1",3,true));
            Map<String,PdfScanIndex.Heading> opening=Collections.singletonMap("Leviticus",
                new PdfScanIndex.Heading(1,2,.24f));
            List<Chapters.Entry> repaired=PdfScanIndex.addVerifiedOpenings(entries,pages,opening);
            assertEquals("Leviticul",repaired.get(2).title);
            assertEquals("1",repaired.get(3).title);
            assertEquals(-1,repaired.get(3).position);
            assertEquals(2,repaired.get(3).pdfPage);
            assertEquals(.24f,repaired.get(3).pdfTop,.001f);
            assertEquals(6,PdfScanIndex.addVerifiedOpenings(repaired,pages,opening).size());
        }finally{context.deleteFile("pdfpages-book-opening-fixture");}
    }

    @Test public void embeddedOutlineUsesFullWrappedTitleAndPageDestination() throws Exception {
        List<String> lines=Arrays.asList("6 Similar title on the wrong page.","Part One.",
            "6 A heading that wraps", "across more than one line", "The start of the chapter.");
        assertArrayEquals(new int[]{2,0},PdfOutline.match("6 A heading that wraps across more than one line",lines,1,5,.3f));
        assertArrayEquals(new int[]{-1,0},PdfOutline.match("6 Similar title on the wrong page",lines,1,5,.3f));
    }

    @Test public void firstImportRunsDetailedPdfPassOnlyWhenRequested() throws Exception {
        android.content.Context c=RuntimeEnvironment.getApplication();
        File file=File.createTempFile("first-scan",".pdf");
        try{
            try(PDDocument doc=new PDDocument()){
                page(doc,"Readable first-import text.",false);
                doc.save(file);
            }
            Ui.prefs().edit().remove(PdfOcr.KEY).remove(PdfColumns.KEY).remove(PdfOcr.DETAILED_KEY).apply();
            List<String> progress=new ArrayList<>();
            android.net.Uri uri=android.net.Uri.fromFile(file);
            Documents.load(c,uri,(name,stage,message,done,total)->progress.add(message));
            assertFalse(progress.stream().anyMatch(s->s.startsWith("Detailed PDF scan")));
            progress.clear();
            Ui.prefs().edit().putBoolean(PdfOcr.DETAILED_KEY,true).apply();
            String id=Documents.load(c,uri,(name,stage,message,done,total)->progress.add(message));
            assertTrue(progress.stream().anyMatch(s->s.startsWith("Detailed PDF scan")));
            assertTrue(Documents.read(c.openFileInput(id),Documents.MAX).contains("Readable first-import text."));
            assertTrue(new File(c.getFilesDir(),"original-"+id+".pdf").isFile());
        }finally{
            Ui.prefs().edit().remove(PdfOcr.DETAILED_KEY).apply();
            file.delete();
        }
    }

    @Test public void suppliedSpanishPdfContainsAllTwentyChapterLinks() throws Exception {
        String path=System.getenv("FOLIO_PDF_FIXTURE");
        org.junit.Assume.assumeTrue(path!=null&&new File(path).isFile());
        android.content.Context c=RuntimeEnvironment.getApplication();
        File original=new File(path);
        PdfPageMap.Builder mapping=new PdfPageMap.Builder();
        String raw;
        try(PDDocument doc=PDDocument.load(original)){
            raw=PdfPages.read(doc,"fixture",Documents.SILENT,null,false,mapping);
        }
        List<String> lines=Passages.split(raw);
        mapping.save(c,"spanish-fixture");
        try{
            PdfPageMap pages=PdfPageMap.load(c,"spanish-fixture",lines.size());
            assertEquals(283,pages.total);
            List<Chapters.Entry> bookmarks=PdfOutline.read(c,original,lines,pages);
            assertEquals(45,bookmarks.size());
            int count=0,matched=0;
            for(Chapters.Entry entry:bookmarks)if(entry.title.matches("^\\d{1,2} .*")){
                count++;
                assertTrue(entry.title.startsWith(count+" "));
                assertTrue(entry.pdfPage>=0);
                if(entry.position>=0){
                    assertEquals(entry.pdfPage+1,pages.at(entry.position));
                    matched++;
                }
            }
            assertEquals(20,count);
            assertEquals("20 chapters should resolve to their reflowed text",20,matched);
        }finally{c.deleteFile("pdfpages-spanish-fixture");}
    }

    @Test public void facingPagesShareOneRunningTitle(){
        String[] joined=PdfPages.joinRunningTitle("Î n ț e l e p c i u n e a\nCAP XXI\nText.",
            "lui Iisus a lui Sirah\nCAP XXIII\nAlt text.");
        assertEquals(Chapters.SIRACH_TITLE+"\n\nCAP XXI\nText.",joined[0]);
        assertEquals("CAP XXIII\nAlt text.",joined[1]);
    }

    @Test public void columnScanRecoversOnlySequentialMarginNumberRuns(){
        List<PdfSelection.Word> words=new ArrayList<>();
        for(int i=0;i<12;i++){
            int y=120+30*i;
            words.add(new PdfSelection.Word(new Rect(20,y,35,y+18),Integer.toString(i+3),i));
            words.add(new PdfSelection.Word(new Rect(55,y,120,y+18),"Left",i));
            words.add(new PdfSelection.Word(new Rect(150,y,250,y+18),"column",i));
            words.add(new PdfSelection.Word(new Rect(520,y,580,y+18),"Right",i));
            words.add(new PdfSelection.Word(new Rect(650,y,740,y+18),"column",i));
        }
        List<String> lines=PdfColumns.read(words,840,900);
        assertEquals("3. Left column",lines.get(0));
        assertEquals("14. Left column",lines.get(11));
        assertEquals("Right column",lines.get(12));
    }

    @Test public void columnScanKeepsReadingOrderAndLeavesMarginalNumbersOut(){
        List<PdfSelection.Word> words=new ArrayList<>();
        for(int y=120;y<=460;y+=30){
            // Scan order alternates sides, like a row-based PDF extractor.
            words.add(new PdfSelection.Word(new Rect(20,y,35,y+18),"23",y));
            words.add(new PdfSelection.Word(new Rect(520,y,580,y+18),"Right",y));
            words.add(new PdfSelection.Word(new Rect(55,y,120,y+18),"Left",y));
            words.add(new PdfSelection.Word(new Rect(150,y,250,y+18),"column",y));
            words.add(new PdfSelection.Word(new Rect(650,y,740,y+18),"column",y));
            words.add(new PdfSelection.Word(new Rect(780,y,803,y+18),"25",y));
        }
        List<String> lines=PdfColumns.read(words,840,900);
        assertEquals(24,lines.size());
        assertEquals(Collections.nCopies(12,"Left column"),lines.subList(0,12));
        assertEquals(Collections.nCopies(12,"Right column"),lines.subList(12,24));
        assertTrue(PdfColumns.read(words.subList(0,6),840,900).isEmpty());
    }

    @Test public void selectWordsInEitherDirection(){
        List<PdfSelection.Word> words=Arrays.asList(
            new PdfSelection.Word(new Rect(10,10,40,30),"One",1),
            new PdfSelection.Word(new Rect(46,10,80,30),"two",1),
            new PdfSelection.Word(new Rect(10,50,60,70),"Three",2));
        assertEquals(1,PdfSelection.nearest(words,50,20));
        assertEquals(-1,PdfSelection.nearest(words,800,800));
        assertEquals("One two\nThree",PdfSelection.range(words,2,0));
        assertEquals("two",PdfSelection.range(words,1,1));
        assertEquals("",PdfSelection.range(words,-1,-1));
        assertEquals("two\nThree",PdfSelection.range(words,1,2));
    }

    @Test public void longPdfRetainsTextBeyondOldLimit() throws Exception {
        char[] body=new char[5000];Arrays.fill(body,'a');
        String page=new String(body);
        StringBuilder text=new StringBuilder();
        for(int i=1;i<900;i++)Documents.appendPdfPage(text,page);
        Documents.appendPdfPage(text,"Apocalipsa\n\nCAP I\n\nTextul de pe ultima pagină.");
        assertTrue(text.length()>4_000_000);
        assertTrue(text.toString().endsWith("Textul de pe ultima pagină.\n\n"));
    }

    @Test public void preserveNarrationPrefixWhenFull() throws Exception {
        StringBuilder text=new StringBuilder("First page");
        char[] huge=new char[Documents.PDF_MAX];Arrays.fill(huge,'a');
        Documents.PdfLimitException full=assertThrows(Documents.PdfLimitException.class,
            ()->Documents.appendPdfPage(text,new String(huge)));
        assertEquals("First page",full.prefix);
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

    @Test public void interruptedImageImportReusesCompletedPages() throws Exception {
        File job=java.nio.file.Files.createTempDirectory("folio-pdf-pages").toFile();
        try(PDDocument doc=new PDDocument()){
            page(doc,null,true);page(doc,null,true);
            List<Integer> first=new ArrayList<>();
            assertThrows(java.util.concurrent.CancellationException.class,()->PdfPages.read(doc,"scan",Documents.SILENT,index->{
                first.add(index);
                if(index==1)throw new java.util.concurrent.CancellationException();
                return Collections.singletonList("Page "+index);
            },job));
            assertEquals(Arrays.asList(0,1),first);
            List<Integer> resumed=new ArrayList<>();
            String result=PdfPages.read(doc,"scan",Documents.SILENT,index->{
                resumed.add(index);return Collections.singletonList("Page "+index);
            },job);
            assertEquals(Collections.singletonList(1),resumed);
            assertEquals("Page 0 Page 1",result.trim().replaceAll("\\s+"," "));
        }finally{ImportCheckpoint.remove(job);}
    }

    @Test public void resumedLegacyImportKeepsExtractedPagesAndPageMap() throws Exception {
        android.content.Context context=RuntimeEnvironment.getApplication();
        File job=java.nio.file.Files.createTempDirectory("folio-pdf-legacy").toFile();
        try(PDDocument doc=new PDDocument()){
            page(doc,null,true);page(doc,null,true);
            ImportCheckpoint.write(new File(job,"pdfbox-1"),"Earlier page.");
            List<Integer> scanned=new ArrayList<>();
            PdfPageMap.Builder mapping=new PdfPageMap.Builder();
            String text=PdfPages.read(doc,"scan",Documents.SILENT,index->{
                scanned.add(index);return Collections.singletonList("Later page.");
            },false,mapping,job);
            assertEquals(Collections.singletonList(1),scanned);
            assertEquals("Earlier page. Later page.",text.trim().replaceAll("\\s+"," "));
            mapping.save(context,"legacy-map-fixture");
            PdfPageMap pages=PdfPageMap.load(context,"legacy-map-fixture",Passages.split(text).size());
            assertEquals(2,pages.total);assertEquals(2,pages.at(1));
        }finally{context.deleteFile("pdfpages-legacy-map-fixture");ImportCheckpoint.remove(job);}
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

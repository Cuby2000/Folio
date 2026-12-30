package app.folio;

import android.content.*;
import android.graphics.*;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.*;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.util.Collections;
import android.graphics.pdf.PdfRenderer;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.List;
import java.util.concurrent.*;
import static app.folio.Reader.*;

/** Read the unchanged original PDF, including diagrams and formulas. */
final class OriginalPdf extends FolioScreen {
    final Reader r; final File file;final String id;
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    TextView counter,returnPage,select,copy;
    View prev,next;
    PdfSelection image;
    FrameLayout pageFrame;
    LinearLayout selectBar;
    ScrollView scroll;
    InkTools ink;
    int page,count;
    volatile int revision;
    Bitmap current;
    PdfRenderer renderer;
    TextRecognizer recognizer;
    List<PdfSelection.Word> cached;
    boolean selecting;
    volatile boolean closed;
    private final int initialPage;
    private final float initialTop;
    OriginalPdf(Reader r,String id){this(r,id,-1,0);}
    OriginalPdf(Reader r,String id,int page,float top){
        super(r);this.r=r;this.id=id;initialPage=page;initialTop=top;
        file=new File(r.getFilesDir(),"original-"+id+".pdf");
    }
    static boolean available(Reader r,String id){return id!=null&&new File(r.getFilesDir(),"original-"+id+".pdf").isFile();}
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);LinearLayout root=r.box(true);root.setBackgroundColor(PAPER);r.pad(root,12,10);
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(i.left+r.dp(12),i.top+r.dp(10),i.right+r.dp(12),i.bottom+r.dp(10));return in;});
        LinearLayout head=r.box(false);root.addView(head,-1,-2);r.icon(head,"Left",48,0,INK,this::dismiss).setContentDescription(tr("Back to reader","Volver al lector","Înapoi la cititor","Retour à la lecture"));
        r.flex(head,r.label(tr("Original PDF","PDF original","PDF original","PDF original"),19,INK,true));
        returnPage=r.actionButton("↶",this::undoPage,false);head.addView(returnPage);returnPage.setVisibility(View.GONE);
        counter=r.label("Opening…",16,MUTED,true);counter.setGravity(Gravity.CENTER);root.addView(counter,-1,-2);
        ink=new InkTools(r,()->{if(r.n!=null)r.n.pause();});root.addView(ink.bar,-1,-2);
        selectBar=r.box(false);root.addView(selectBar,-1,-2);
        selectBar.setVisibility(View.GONE);
        copy=r.actionButton(tr("Copy","Copiar","Copiază","Copier"),()->copy(image.selectedText()),true);
        r.flex(selectBar,copy);
        r.flex(selectBar,r.actionButton(tr("Page text","Texto de página","Textul paginii","Texte de la page"),this::showText,false));
        r.flex(selectBar,r.actionButton(Ui.s(R.string.ui_done),this::clearSelection,false));
        scroll=new ScrollView(r);pageFrame=new FrameLayout(r);image=new PdfSelection(r);
        image.changed=()->copy.setEnabled(image.selected());
        counter.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        image.setAdjustViewBounds(true);image.setScaleType(ImageView.ScaleType.FIT_CENTER);image.setContentDescription("Original PDF page");pageFrame.addView(image,new FrameLayout.LayoutParams(-1,-2));scroll.addView(pageFrame,-1,-2);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout actions=r.box(false);root.addView(actions,-1,-2);
        prev=r.icon(actions,"Left",48,0,INK,()->open(page-1));
        prev.setContentDescription(tr("Previous page","Página anterior","Pagina anterioară","Page précédente"));
        select=r.actionButton(selectLabel(),this::recognize,false);
        r.flex(actions,select);
        r.flex(actions,r.actionButton(tr("Go to page","Ir a página","Mergi la pagina","Aller à la page"),()->{
            EditText field=Controls.input(r);field.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
            new FolioSheet.Builder(r).setTitle("Page 1–"+count).setView(field).setPositiveButton("Go",(d,i)->{try{int p=Integer.parseInt(field.getText().toString())-1;if(p>=0&&p<count)open(p);}catch(NumberFormatException ignored){}}).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
        },false));
        next=r.icon(actions,"Right",48,0,INK,()->open(page+1));
        next.setContentDescription(tr("Next page","Página siguiente","Pagina următoare","Page suivante"));
        for(LinearLayout bar:new LinearLayout[]{actions,selectBar})
            for(int i=0;i<bar.getChildCount();i++)bar.getChildAt(i).setMinimumHeight(r.dp(48));
        setContentView(root);open(initialPage>=0?initialPage:Ui.prefs().getInt("pdfPage."+id,0));
    }
    String selectLabel(){return tr("Select text","Seleccionar texto","Selectează text","Sélectionner le texte");}
    String pageLabel(){return tr("Page","Página","Pagina","Page")+" "+(page+1)+" / "+count;}
    void copy(String text){
        if(text.isEmpty())return;
        r.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText(pageLabel(),text));
        if(Build.VERSION.SDK_INT<33)Ui.notifyUser(tr("Copied","Copiado","Copiat","Copié"));
    }
    void showText(){
        TextView text=r.label(image.allText(),18,INK,false);
        text.setTextIsSelectable(true);
        new FolioSheet.Builder(r).setTitle(pageLabel()).setView(text)
            .setPositiveButton(tr("Copy all","Copiar todo","Copiază tot","Tout copier"),(d,i)->copy(image.allText()))
            .setNegativeButton(Ui.s(R.string.ui_done),null).show();
    }
    void clearSelection(){
        selecting=false;image.setWords(Collections.emptyList());
        selectBar.setVisibility(View.GONE);ink.bar.setVisibility(View.VISIBLE);
        select.setVisibility(View.VISIBLE);select.setEnabled(current!=null);
        if(count>0)counter.setText(pageLabel());
    }
    void showSelection(){
        select.setEnabled(true);
        if(cached.isEmpty()){
            counter.setText(tr("No text recognized","No se reconoció texto","Niciun text recunoscut","Aucun texte reconnu"));
            return;
        }
        selecting=true;
        image.setWords(cached);
        ink.bar.setVisibility(View.GONE);selectBar.setVisibility(View.VISIBLE);select.setVisibility(View.GONE);
        counter.setText(tr("Tap a word or hold and drag","Toca una palabra o mantén y arrastra",
            "Atinge un cuvânt sau ține apăsat și trage","Touchez un mot ou maintenez et faites glisser"));
    }
    void recognize(){
        if(closed||current==null)return;
        ink.setDrawing(false);
        if(cached!=null){showSelection();return;}
        final int ticket=revision;
        final Bitmap bitmap=current;
        select.setEnabled(false);ink.mode.setEnabled(false);
        counter.setText(tr("Finding text…","Buscando texto…","Se caută text…","Recherche du texte…"));
        worker.execute(()->{
            if(closed||ticket!=revision)return;
            try{
                if(recognizer==null)recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
                Text text=Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap,0)));
                List<PdfSelection.Word> result=PdfSelection.words(text);
                r.runOnUiThread(()->{
                    if(closed||ticket!=revision)return;
                    ink.mode.setEnabled(true);cached=result;showSelection();
                });
            }catch(Exception|LinkageError error){
                r.runOnUiThread(()->{
                    if(closed||ticket!=revision)return;
                    ink.mode.setEnabled(true);select.setEnabled(true);
                    counter.setText(tr("Could not recognize text. Try again.","No se pudo reconocer el texto. Inténtalo de nuevo.",
                        "Textul nu a fost recunoscut. Reîncearcă.","Échec de reconnaissance. Réessayez."));
                });
            }
        });
    }
    @Override public void onBackPressed(){
        if(selecting)clearSelection();else super.onBackPressed();
    }
    String historyKey(){return "pdfHistory."+id;}
    List<Integer> history(){return PositionHistory.decode(Ui.prefs().getString(historyKey(),""),count);}
    void updateReturnPage(){List<Integer> h=history();returnPage.setVisibility(h.isEmpty()?View.GONE:View.VISIBLE);if(!h.isEmpty()){
            returnPage.setText("↶ "+(h.get(0)+1));
            returnPage.setContentDescription(tr("Return to page","Volver a la página","Înapoi la pagina","Revenir à la page")+" "+(h.get(0)+1));
        }}
    void undoPage(){List<Integer> h=history();if(!h.isEmpty())open(h.get(0),true);}
    void open(int requested){open(requested,false);}
    void open(int requested,boolean undo){
        if(closed)return;
        clearSelection();select.setEnabled(false);
        final int origin=page;final boolean hadPage=count>0;returnPage.setEnabled(false);int ticket=++revision;prev.setEnabled(false);next.setEnabled(false);ink.setDrawing(false);ink.mode.setEnabled(false);
        worker.execute(()->{
            if(closed||ticket!=revision)return;
            try{
                // Keep one file descriptor and cross-reference table for the viewer.
                if(renderer==null){
                    ParcelFileDescriptor fd=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY);
                    try{renderer=new PdfRenderer(fd);}
                    catch(Exception error){fd.close();throw error;}
                }
                int total=renderer.getPageCount();if(total<1)throw new IOException("Empty PDF");int p=Math.max(0,Math.min(requested,total-1));
                Bitmap bitmap;
                try(PdfRenderer.Page source=renderer.openPage(p)){
                    double scale=PdfOcr.scale(source.getWidth(),source.getHeight());
                    bitmap=Bitmap.createBitmap(Math.max(1,(int)(source.getWidth()*scale)),Math.max(1,(int)(source.getHeight()*scale)),Bitmap.Config.ARGB_8888);
                    bitmap.setDensity(Bitmap.DENSITY_NONE);bitmap.eraseColor(Color.WHITE);source.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                }
                r.runOnUiThread(()->{if(closed||ticket!=revision){bitmap.recycle();return;}page=p;count=total;List<Integer> h=history();if(hadPage&&p!=origin)Ui.prefs().edit().putString(historyKey(),undo?PositionHistory.remove(h,p):PositionHistory.push(h,origin)).apply();returnPage.setEnabled(true);updateReturnPage();
                    current=bitmap;cached=null;select.setEnabled(true);
                    ink.reset();if(pageFrame.getChildCount()>1)pageFrame.removeViewAt(1);
                    image.setImageBitmap(bitmap);scroll.scrollTo(0,0);
                    if(!hadPage&&p==initialPage&&initialTop>0)scroll.post(()->{
                        if(!closed&&ticket==revision)scroll.scrollTo(0,Math.round(initialTop*image.getHeight()));
                    });
                    pageFrame.addView(ink.layer(InkStore.key(id,"pdf",p,"")),new FrameLayout.LayoutParams(-1,-1));ink.mode.setEnabled(true);counter.setText(pageLabel());prev.setEnabled(p>0);next.setEnabled(p<total-1);Ui.prefs().edit().putInt("pdfPage."+id,p).apply();});
            }catch(Exception e){r.runOnUiThread(()->{if(!closed&&ticket==revision){counter.setText("Could not display this PDF.");select.setEnabled(current!=null);ink.mode.setEnabled(current!=null);returnPage.setEnabled(true);prev.setEnabled(page>0);next.setEnabled(page<count-1);}});}
        });
    }
    @Override public void dismiss(){
        if(closed)return;
        closed=true;
        worker.execute(()->{
            if(renderer!=null)renderer.close();
            if(recognizer!=null)recognizer.close();
        });
        worker.shutdown();super.dismiss();
    }
}

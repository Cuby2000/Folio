package app.folio;

import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.concurrent.*;
import static app.folio.Reader.*;

/** Read the unchanged original PDF, including diagrams and formulas. */
final class OriginalPdf extends FolioScreen {
    final Reader r; final File file;final String id;
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    TextView counter,prev,next;ImageView image;FrameLayout pageFrame;InkTools ink;int page,count,revision;
    volatile boolean closed;
    OriginalPdf(Reader r,String id){super(r);this.r=r;this.id=id;file=new File(r.getFilesDir(),"original-"+id+".pdf");}
    static boolean available(Reader r,String id){return id!=null&&new File(r.getFilesDir(),"original-"+id+".pdf").isFile();}
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);LinearLayout root=r.box(true);root.setBackgroundColor(PAPER);r.pad(root,12,10);
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(i.left+r.dp(12),i.top+r.dp(10),i.right+r.dp(12),i.bottom+r.dp(10));return in;});
        LinearLayout head=r.box(false);root.addView(head,-1,-2);r.flex(head,r.label("Original PDF",24,INK,true));head.addView(r.actionButton("Back to reader",this::dismiss,false));
        counter=r.label("Opening…",16,MUTED,true);counter.setGravity(Gravity.CENTER);root.addView(counter,-1,-2);
        ink=new InkTools(r,()->{if(r.n!=null)r.n.pause();});root.addView(ink.bar,-1,-2);
        ScrollView scroll=new ScrollView(r);pageFrame=new FrameLayout(r);image=new ImageView(r);image.setAdjustViewBounds(true);image.setScaleType(ImageView.ScaleType.FIT_CENTER);image.setContentDescription("Original PDF page");pageFrame.addView(image,new FrameLayout.LayoutParams(-1,-2));scroll.addView(pageFrame,-1,-2);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout row=r.box(false);root.addView(row,-1,-2);prev=r.actionButton("Previous page",()->open(page-1),false);next=r.actionButton("Next page",()->open(page+1),false);r.flex(row,prev);r.flex(row,next);
        root.addView(r.actionButton("Go to page",()->{
            EditText field=Controls.input(r);field.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
            new FolioSheet.Builder(r).setTitle("Page 1–"+count).setView(field).setPositiveButton("Go",(d,i)->{try{int p=Integer.parseInt(field.getText().toString())-1;if(p>=0&&p<count)open(p);}catch(NumberFormatException ignored){}}).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
        },false),-1,-2);
        setContentView(root);open(Ui.prefs().getInt("pdfPage."+id,0));
    }
    void open(int requested){
        if(closed)return;int ticket=++revision;prev.setEnabled(false);next.setEnabled(false);ink.setDrawing(false);ink.mode.setEnabled(false);ink.reset();if(pageFrame.getChildCount()>1)pageFrame.removeViewAt(1);
        worker.execute(()->{
            try(ParcelFileDescriptor fd=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY);PdfRenderer renderer=new PdfRenderer(fd)){
                int total=renderer.getPageCount();if(total<1)throw new IOException("Empty PDF");int p=Math.max(0,Math.min(requested,total-1));
                Bitmap bitmap;
                try(PdfRenderer.Page source=renderer.openPage(p)){
                    float scale=Math.min(1600f/source.getWidth(),2400f/source.getHeight());
                    bitmap=Bitmap.createBitmap(Math.max(1,(int)(source.getWidth()*scale)),Math.max(1,(int)(source.getHeight()*scale)),Bitmap.Config.ARGB_8888);
                    bitmap.eraseColor(Color.WHITE);source.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                }
                r.runOnUiThread(()->{if(closed||ticket!=revision){bitmap.recycle();return;}page=p;count=total;image.setImageBitmap(bitmap);pageFrame.addView(ink.layer(InkStore.key(id,"pdf",p,"")),new FrameLayout.LayoutParams(-1,-1));ink.mode.setEnabled(true);counter.setText("Page "+(p+1)+" / "+total);prev.setEnabled(p>0);next.setEnabled(p<total-1);Ui.prefs().edit().putInt("pdfPage."+id,p).apply();});
            }catch(Exception e){r.runOnUiThread(()->{if(!closed&&ticket==revision)counter.setText("Could not display this PDF.");});}
        });
    }
    @Override public void dismiss(){closed=true;worker.shutdownNow();super.dismiss();}
}

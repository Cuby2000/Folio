package app.folio;

import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import static app.folio.Reader.*;

/** Reusable pen tools. The layer never consumes touches when in reading/scroll mode. */
final class InkTools {
    final Reader r;final LinearLayout bar,controls,colors;final TextView mode,status;
    final ArrayList<InkLayer> layers=new ArrayList<>();InkLayer last;
    boolean drawing,marker,eraser;int color=0xff245843,width=3;
    final Runnable begin;
    java.util.function.Consumer<Boolean> onMode=on->{};
    InkTools(Reader r,Runnable begin){
        this.r=r;this.begin=begin;
        bar=r.box(true);r.pad(bar,8,4);GlassUI.raised(r,bar,18);
        LinearLayout top=r.box(false);bar.addView(top,-1,-2);
        mode=r.actionButton("Draw on page",this::toggle,true);r.flex(top,mode);
        status=r.label("Read / scroll",12,MUTED,true);r.pad(status,6,0);top.addView(status);
        controls=r.box(true);bar.addView(controls,-1,-2);
        LinearLayout actions=r.box(false);controls.addView(actions,-1,-2);
        r.flex(actions,r.actionButton("Pen",()->{marker=false;eraser=false;toolStatus();},false));
        r.flex(actions,r.actionButton("Marker",()->{marker=true;eraser=false;toolStatus();},false));
        r.flex(actions,r.actionButton("Eraser",()->{eraser=true;toolStatus();},false));
        colors=r.box(false);controls.addView(colors,-1,-2);
        int[] palette={0xff222222,0xff245843,0xff2159aa,0xffb62d36,0xffca841a,0xff873eb2,0xffffffff};
        for(int c:palette){TextView sw=r.label("",14,INK,true);sw.setContentDescription("Ink "+Themes.hex(c));GradientDrawableFix.color(r,sw,c);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,r.dp(42),1);lp.setMargins(r.dp(3),r.dp(3),r.dp(3),r.dp(3));colors.addView(sw,lp);
            sw.setFocusable(true);sw.setOnClickListener(v->{color=c;eraser=false;toolStatus();});
        }
        LinearLayout bottom=r.box(false);controls.addView(bottom,-1,-2);
        r.flex(bottom,r.actionButton("Width",()->new FolioSheet.Builder(r).setTitle("Pen thickness").setSingleChoiceItems(new String[]{"Fine","Medium","Bold","Extra bold"},width==1?0:width==3?1:width==6?2:3,(d,i)->{width=new int[]{1,3,6,10}[i];toolStatus();}).setNegativeButton(Ui.s(R.string.ui_cancel),null).show(),false));
        r.flex(bottom,r.actionButton("Undo",()->{if(last!=null)last.undo();},false));
        r.flex(bottom,r.actionButton("Clear",this::clear,false));
        controls.setVisibility(View.GONE);
    }
    // Separate stroke color from theme palettes, including white ink for dark pages.
    static final class GradientDrawableFix {
        static void color(Reader r,View v,int c){android.graphics.drawable.GradientDrawable d=GlassUI.solid(r,c,12);d.setStroke(r.dp(1),0xff858585);v.setBackground(d);}
    }
    void toggle(){setDrawing(!drawing);}
    void setDrawing(boolean on){
        if(on)begin.run();drawing=on;onMode.accept(on);mode.setText(on?"Done / scroll":"Draw on page");controls.setVisibility(on?View.VISIBLE:View.GONE);
        for(InkLayer l:layers)l.invalidate();toolStatus();
    }
    void toolStatus(){status.setText(!drawing?"Read / scroll":eraser?"Eraser":marker?"Marker":"Pen · "+width);}
    void reset(){layers.clear();last=null;}
    InkLayer layer(String key){InkLayer l=new InkLayer(this,key);layers.add(l);return l;}
    void clear(){
        if(last==null){Ui.notifyUser("Touch the drawing area first.");return;}
        InkLayer target=last;new FolioSheet.Builder(r).setTitle("Clear ink in this area?").setMessage("Only the selected sentence or PDF page is affected.").setPositiveButton("Clear",(d,i)->target.clearInk()).setNegativeButton(Ui.s(R.string.ui_cancel),null).show();
    }
    void saved(IOException error){r.runOnUiThread(()->{if(r.isDestroyed())return;if(error==null)status.setText("Saved");else{status.setText("Not saved");Ui.notifyUser("Could not save drawing. Undo or make another edit to retry.");}});}
}
final class InkLayer extends View {
    final InkTools tools;final String key;final File root;
    final ArrayList<InkStore.Stroke> strokes=new ArrayList<>();
    final ArrayDeque<List<InkStore.Stroke>> history=new ArrayDeque<>();
    final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);final Path path=new Path();
    ArrayList<Float> live;int liveColor,pointer=-1;float liveWidth;boolean liveMarker,changed,loadFailed;
    InkLayer(InkTools tools,String key){
        super(tools.r);this.tools=tools;this.key=key;root=tools.r.getFilesDir();
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        try{strokes.addAll(InkStore.load(root,key));}catch(IOException e){loadFailed=true;Ui.notifyUser("A saved drawing could not be opened; original data kept.");}
    }
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);for(InkStore.Stroke s:strokes)draw(canvas,s);
        if(live!=null&&!live.isEmpty())draw(canvas,new InkStore.Stroke(liveColor,liveWidth,liveMarker,points()));
        if(tools.drawing&&tools.last==this){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1);paint.setColor(0x88407888);canvas.drawRect(1,1,getWidth()-1,getHeight()-1,paint);}
    }
    void draw(Canvas c,InkStore.Stroke s){
        paint.setColor(s.color);paint.setAlpha(s.marker?85:255);paint.setStrokeWidth(Math.max(1,s.width*getWidth()));
        paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);paint.setStyle(Paint.Style.STROKE);
        path.reset();float[] p=s.points;path.moveTo(p[0]*getWidth(),p[1]*getHeight());
        for(int i=2;i<p.length;i+=2)path.lineTo(p[i]*getWidth(),p[i+1]*getHeight());
        if(p.length==2){paint.setStyle(Paint.Style.FILL);c.drawCircle(p[0]*getWidth(),p[1]*getHeight(),paint.getStrokeWidth()/2,paint);}else c.drawPath(path,paint);
        paint.setAlpha(255);
    }
    float clamp(float x){return Math.max(0,Math.min(1,x));}
    void append(float x,float y){
        if(live.size()>=8000)return;float a=clamp(x/Math.max(1,getWidth())),b=clamp(y/Math.max(1,getHeight()));
        if(live.size()>=2&&Math.abs(live.get(live.size()-2)-a)+Math.abs(live.get(live.size()-1)-b)<.001f)return;live.add(a);live.add(b);
    }
    float[] points(){float[] p=new float[live.size()];for(int i=0;i<p.length;i++)p[i]=live.get(i);return p;}
    void remember(){history.addLast(new ArrayList<>(strokes));while(history.size()>20)history.removeFirst();}
    void undo(){if(history.isEmpty())return;strokes.clear();strokes.addAll(history.removeLast());persist();}
    void clearInk(){if(loadFailed||strokes.isEmpty())return;remember();strokes.clear();persist();}
    void persist(){invalidate();tools.status.setText("Saving…");InkStore.save(root,key,strokes,tools::saved);}
    boolean closeTo(InkStore.Stroke s,float x,float y){
        float[] p=s.points;float radius=tools.r.dp(18)+s.width*getWidth()/2;
        for(int i=0;i<p.length;i+=2){
            float ax=p[i]*getWidth(),ay=p[i+1]*getHeight(),bx=i+2<p.length?p[i+2]*getWidth():ax,by=i+3<p.length?p[i+3]*getHeight():ay;
            float dx=bx-ax,dy=by-ay,length=dx*dx+dy*dy;
            float t=length==0?0:clamp(((x-ax)*dx+(y-ay)*dy)/length);
            if(Math.hypot(x-ax-t*dx,y-ay-t*dy)<=radius)return true;
        }return false;
    }
    void erase(float x,float y){for(int i=strokes.size()-1;i>=0;i--)if(closeTo(strokes.get(i),x,y)){if(!changed){remember();changed=true;}strokes.remove(i);}invalidate();}
    @Override public boolean onTouchEvent(android.view.MotionEvent e){
        if(!tools.drawing||loadFailed||getWidth()==0||getHeight()==0)return false;
        int action=e.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            if(tools.last!=null)tools.last.invalidate();tools.last=this;getParent().requestDisallowInterceptTouchEvent(true);
            pointer=e.getPointerId(0);changed=false;
            if(tools.eraser)erase(e.getX(),e.getY());
            else{live=new ArrayList<>();liveColor=tools.color;liveMarker=tools.marker;liveWidth=Math.min(.2f,tools.r.dp(tools.marker?Math.max(10,tools.width*4):tools.width)/(float)getWidth());append(e.getX(),e.getY());}
            invalidate();return true;
        }
        if(pointer<0)return false;
        int index=e.findPointerIndex(pointer);
        if(action==MotionEvent.ACTION_MOVE&&index>=0){
            if(live!=null){for(int i=0;i<e.getHistorySize();i++)append(e.getHistoricalX(index,i),e.getHistoricalY(index,i));append(e.getX(index),e.getY(index));}
            else erase(e.getX(index),e.getY(index));invalidate();return true;
        }
        if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL||(action==MotionEvent.ACTION_POINTER_UP&&e.getPointerId(e.getActionIndex())==pointer)){
            if(live!=null){
                if(action!=MotionEvent.ACTION_CANCEL&&index>=0){append(e.getX(index),e.getY(index));int total=live.size()/2;for(InkStore.Stroke s:strokes)total+=s.points.length/2;
                    if(strokes.size()<InkStore.MAX_STROKES&&total<=InkStore.MAX_POINTS&&!live.isEmpty()){remember();strokes.add(new InkStore.Stroke(liveColor,liveWidth,liveMarker,points()));changed=true;}else Ui.notifyUser("Drawing limit reached; erase some ink first.");
                }live=null;
            }
            pointer=-1;getParent().requestDisallowInterceptTouchEvent(false);if(changed)persist();else invalidate();return true;
        }return true;
    }
}

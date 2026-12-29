package app.folio;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.widget.ImageView;
import com.google.mlkit.vision.text.Text;
import java.util.*;

/** OCR boxes stay in the rendered bitmap's coordinates, including after a resize. */
final class PdfSelection extends ImageView {
    static final class Word {
        final Rect box;
        final String text;
        final int line;
        Word(Rect box,String text,int line){this.box=box;this.text=text;this.line=line;}
    }
    static List<Word> words(Text page){
        List<Word> result=new ArrayList<>();
        int row=0;
        for(Text.TextBlock block:page.getTextBlocks()){
            for(Text.Line line:block.getLines()){
                row++;
                int start=result.size();
                for(Text.Element element:line.getElements()){
                    Rect box=element.getBoundingBox();
                    if(box!=null&&!box.isEmpty())result.add(new Word(box,element.getText(),row));
                }
                if(start==result.size()&&line.getBoundingBox()!=null)
                    result.add(new Word(line.getBoundingBox(),line.getText(),row));
            }
        }
        return result;
    }

    private final Paint paint=new Paint();
    private final GestureDetector gestures;
    private List<Word> words=Collections.emptyList();
    private int anchor=-1,end=-1;
    private boolean dragging;
    Runnable changed=()->{};

    PdfSelection(Context context){
        super(context);
        gestures=new GestureDetector(context,new GestureDetector.SimpleOnGestureListener(){
            @Override public boolean onDown(MotionEvent e){return true;}
            @Override public boolean onSingleTapUp(MotionEvent e){
                select(hit(e),false);performClick();return true;
            }
            @Override public void onLongPress(MotionEvent e){
                int word=hit(e);
                if(word<0)return;
                select(word,true);
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                getParent().requestDisallowInterceptTouchEvent(true);
            }
        });
    }

    void setWords(List<Word> value){words=value;select(-1,false);}
    boolean selected(){return anchor>=0;}
    String selectedText(){return range(words,anchor,end);}
    String allText(){return range(words,0,words.size()-1);}
    static String range(List<Word> words,int a,int b){
        int start=Math.min(a,b),stop=Math.max(a,b);
        if(start<0||stop>=words.size())return "";
        StringBuilder out=new StringBuilder();
        for(int i=start;i<=stop;i++){
            Word word=words.get(i);
            if(i>start)out.append(word.line==words.get(i-1).line?' ':'\n');
            out.append(word.text);
        }
        return out.toString();
    }
    private void select(int index,boolean drag){
        anchor=end=index;dragging=drag;
        invalidate();changed.run();
    }
    private int hit(MotionEvent e){
        Matrix inverse=new Matrix();
        if(!getImageMatrix().invert(inverse))return -1;
        float[] p={e.getX(),e.getY()};
        inverse.mapPoints(p);
        return nearest(words,p[0],p[1]);
    }
    static int nearest(List<Word> words,float x,float y){
        int best=-1;
        float distance=Float.MAX_VALUE;
        for(int i=0;i<words.size();i++){
            Rect b=words.get(i).box;
            float dx=Math.max(0,Math.max(b.left-x,x-b.right));
            float dy=Math.max(0,Math.max(b.top-y,y-b.bottom));
            float d=dx*dx+dy*dy;
            if(d<distance&&d<=.36f*b.height()*b.height()){best=i;distance=d;}
        }
        return best;
    }
    @Override public boolean performClick(){super.performClick();return true;}
    @Override public boolean onTouchEvent(MotionEvent e){
        if(words.isEmpty())return false;
        gestures.onTouchEvent(e);
        if(dragging){
            int at=hit(e);
            if(at>=0&&at!=end){end=at;invalidate();}
            if(e.getActionMasked()==MotionEvent.ACTION_UP||e.getActionMasked()==MotionEvent.ACTION_CANCEL){
                dragging=false;getParent().requestDisallowInterceptTouchEvent(false);
            }
        }
        return true;
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        if(words.isEmpty())return;
        c.save();c.concat(getImageMatrix());
        for(int i=0;i<words.size();i++){
            Rect b=words.get(i).box;
            if(i>=Math.min(anchor,end)&&i<=Math.max(anchor,end)){
                paint.setColor(0x77358cf5);c.drawRect(b,paint);
            }else{
                paint.setColor(0x884780b8);
                c.drawRect(b.left,b.bottom,b.right,b.bottom+Math.max(2,b.height()/16),paint);
            }
        }
        c.restore();
    }
}

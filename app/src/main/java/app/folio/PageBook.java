package app.folio;

import android.animation.*;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.text.*;
import android.text.style.BackgroundColorSpan;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.*;
import java.util.*;

/** Reflowable pages, with a finger-controlled folded-paper preview. */
final class PageBook extends FrameLayout {
    final Reader r;
    final TextView text;
    final Fold overlay;
    Block block;
    int current=-1;
    String styleKey="",bookKey="";
    int shownPos=-1,shownStart=-1;
    boolean draggingPage,settling,eligible,automaticTurn;
    float downX,downY,fraction;
    long downTime;
    int direction,margin,vertical;
    Bitmap front,back;
    Block targetBlock;
    int target=-1;
    ValueAnimator settle;
    static final class Block {
        final int first;
        final int[] starts;
        final String content;
        final ArrayList<Integer> pages=new ArrayList<>();
        Block(int f,List<String> lines){
            first=f;int count=Math.min(Reader.PAGE,lines.size()-f);starts=new int[count+1];
            StringBuilder b=new StringBuilder();
            for(int i=0;i<count;i++){starts[i]=b.length();b.append(lines.get(f+i));if(i+1<count)b.append('\n');}
            starts[count]=b.length();content=b.toString();
        }
        int local(int offset){
            int i=Arrays.binarySearch(starts,Math.max(0,offset));
            if(i<0)i=-i-2;
            return Math.max(0,Math.min(starts.length-2,i));
        }
        int sentence(int offset){return first+local(offset);}
        int character(int offset){return Math.max(0,offset-starts[local(offset)]);}
        int end(int page){return page+1<pages.size()?pages.get(page+1):content.length();}
        int pageAt(int offset){int i=Collections.binarySearch(pages,offset);return Math.max(0,i>=0?i:-i-2);}
    }
    PageBook(Reader r){
        super(r);this.r=r;
        text=new TextView(r);
        addView(text,new FrameLayout.LayoutParams(-1,-1));
        overlay=new Fold();addView(overlay,new FrameLayout.LayoutParams(-1,-1));overlay.setVisibility(GONE);
        r.installWordSelection(text,0);
        text.setOnClickListener(v->{if(r.wordSelection==null&&r.focusedReading)r.focusReading();});
        setFocusable(true);
    }
    void resetAnchor(){shownPos=-1;shownStart=-1;}
    void configure(TextView t){
        t.setTextSize(r.n.prefs.getInt("font",20));t.setTypeface(r.readingFace(r.readerFont()));
        t.setTextColor(r.night?0xffe6eee9:0xff333b49);
        t.setGravity(Gravity.TOP|Gravity.START);t.setIncludeFontPadding(false);
        t.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE);
        t.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
        t.setJustificationMode(r.n.prefs.getBoolean("justifyText",false)?android.graphics.text.LineBreaker.JUSTIFICATION_MODE_INTER_WORD:android.graphics.text.LineBreaker.JUSTIFICATION_MODE_NONE);
        t.setLineSpacing(r.dp(r.n.prefs.getBoolean("spacing",false)?10:4),1.05f);
        t.setPadding(margin,vertical,margin,vertical);
        t.setBackground(r.paper());
    }
    StaticLayout layout(String s,int width){
        return StaticLayout.Builder.obtain(s,0,s.length(),text.getPaint(),width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false)
            .setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE)
            .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
            .setLineSpacing(text.getLineSpacingExtra(),text.getLineSpacingMultiplier())
            .setJustificationMode(text.getJustificationMode()).build();
    }
    Block paginate(int first){
        Block b=new Block(first,r.n.lines);
        int width=Math.max(1,getWidth()-margin*2);
        int height=Math.max(1,getHeight()-vertical*2-r.dp(3));
        StaticLayout l=layout(b.content,width);
        b.pages.add(0);
        int firstLine=0;
        for(int i=1;i<l.getLineCount();i++){
            if(l.getLineBottom(i)-l.getLineTop(firstLine)>height){
                int start=l.getLineStart(i);
                if(start>b.pages.get(b.pages.size()-1)&&start<b.content.length()){b.pages.add(start);firstLine=i;}
            }
        }
        return b;
    }
    int offsetForPosition(Block b){
        int local=Math.max(0,Math.min(b.starts.length-2,r.n.pos-b.first)),extra=0;
        if(r.n.playing)extra=Math.max(0,r.n.start);
        else{
            String raw=r.n.prefs.getString("pageAnchor."+r.n.id,"");
            String[] parts=raw.split(":");
            try{if(parts.length==2&&Integer.parseInt(parts[0])==r.n.pos)extra=Math.max(0,Integer.parseInt(parts[1]));}catch(NumberFormatException ignored){}
        }
        return b.starts[local]+Math.min(extra,Math.max(0,r.n.lines.get(r.n.pos).length()-1));
    }
    void sync(){
        if(!r.bookPages()||r.n.loading||r.n.lines.isEmpty()||getWidth()<r.dp(90)||getHeight()<r.dp(90)||draggingPage||settling)return;
        if(r.wordSelection!=null)return;
        margin=Math.min(getWidth()/4,r.dp(r.n.prefs.getInt("readerMargin",16)+8));vertical=r.dp(12);
        String key=getWidth()+":"+getHeight()+":"+margin+":"+r.readerFont()+":"+r.n.prefs.getInt("font",20)+":"+r.n.prefs.getBoolean("spacing",false)+":"+r.n.prefs.getBoolean("justifyText",false)+":"+r.pageTheme()+":"+r.paperIntensity()+":"+r.focusedReading;
        boolean changed=!key.equals(styleKey)||!r.n.id.equals(bookKey);
        if(changed){styleKey=key;bookKey=r.n.id;configure(text);block=null;current=-1;}
        int first=r.n.pos/Reader.PAGE*Reader.PAGE;
        Block next=block==null||block.first!=first?paginate(first):block;
        int at=next.pageAt(offsetForPosition(next));
        if(!changed&&block!=null&&current>=0&&(next!=block||at!=current)&&r.n.playing&&!r.showingHome&&isShown()&&r.tracking&&ValueAnimator.areAnimatorsEnabled()&&shownPos>=0&&r.n.pos>=shownPos&&r.n.pos<=shownPos+1){
            if(prepareTarget(next,at,1)){automaticTurn=true;finishTurn(true);return;}
        }
        if(next!=block){block=next;current=-1;}
        if(at!=current||shownPos!=r.n.pos||shownStart!=r.n.start||changed){
            current=at;shownPos=r.n.pos;shownStart=r.n.start;
            text.setText(pageText(block,at,true));
        }
    }
    CharSequence pageText(Block b,int p,boolean highlight){
        int start=b.pages.get(p),end=b.end(p);
        SpannableString s=new SpannableString(b.content.substring(start,end));
        if(highlight&&!r.focusedReading&&r.n.playing&&r.n.pos>=b.first&&r.n.pos<b.first+b.starts.length-1){
            int local=r.n.pos-b.first;
            int from=Math.max(start,b.starts[local]+Math.max(0,r.n.start)),to=Math.min(end,b.starts[local]+Math.max(r.n.start+1,r.n.end));
            if(to>from&&to-start<=s.length())s.setSpan(new BackgroundColorSpan(r.night?0xffa53e28:0xffffd5a5),from-start,to-start,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return s;
    }
    int sentenceAt(int selection){
        if(block==null||current<0)return r.n.pos;
        return block.sentence(block.pages.get(current)+Math.max(0,selection));
    }
    boolean prepare(int dir){
        if(block==null||current<0||r.wordSelection!=null)return false;
        targetBlock=block;target=current+dir;
        if(target>=block.pages.size()){
            int next=block.first+Reader.PAGE;if(next>=r.n.lines.size())return false;
            targetBlock=paginate(next);target=0;
        }else if(target<0){
            int previous=block.first-Reader.PAGE;if(previous<0)return false;
            targetBlock=paginate(previous);target=targetBlock.pages.size()-1;
        }
        return prepareTarget(targetBlock,target,dir);
    }
    boolean prepareTarget(Block next,int at,int dir){
        targetBlock=next;target=at;direction=dir;
        try{
            front=Bitmap.createBitmap(getWidth(),getHeight(),Bitmap.Config.ARGB_8888);
            text.draw(new Canvas(front));
            back=Bitmap.createBitmap(getWidth(),getHeight(),Bitmap.Config.ARGB_8888);
            TextView preview=new TextView(r);configure(preview);preview.setText(pageText(targetBlock,target,false));
            preview.measure(MeasureSpec.makeMeasureSpec(getWidth(),MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(getHeight(),MeasureSpec.EXACTLY));preview.layout(0,0,getWidth(),getHeight());preview.draw(new Canvas(back));
        }catch(OutOfMemoryError|RuntimeException ex){release();return false;}
        fraction=0;overlay.setVisibility(VISIBLE);return true;
    }
    @Override public boolean onInterceptTouchEvent(android.view.MotionEvent e){
        if(settling)return true;
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                downX=e.getX();downY=e.getY();downTime=e.getEventTime();eligible=r.wordSelection==null;break;
            case MotionEvent.ACTION_POINTER_DOWN:eligible=false;break;
            case MotionEvent.ACTION_MOVE:
                float dx=e.getX()-downX,dy=e.getY()-downY;
                if(eligible&&e.getEventTime()-downTime<600&&Math.abs(dx)>ViewConfiguration.get(r).getScaledTouchSlop()*1.5f&&Math.abs(dx)>Math.abs(dy)*1.4f){
                    eligible=false;if(prepare(dx<0?1:-1)){draggingPage=true;return true;}
                }
                break;
            default:break;
        }
        return false;
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        if(settling)return true;
        if(!draggingPage){
            if(e.getActionMasked()==MotionEvent.ACTION_UP){performClick();if(r.focusedReading)r.focusReading();}
            return true;
        }
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_MOVE:
                fraction=Math.max(0,Math.min(1,direction*(downX-e.getX())/Math.max(1,getWidth())));overlay.invalidate();return true;
            case MotionEvent.ACTION_UP:
                boolean finish=fraction>.32f||(fraction>.10f&&e.getEventTime()-downTime<260);
                finishTurn(finish);return true;
            case MotionEvent.ACTION_CANCEL:case MotionEvent.ACTION_POINTER_DOWN:
                finishTurn(false);return true;
            default:return true;
        }
    }
    @Override public boolean performClick(){super.performClick();return true;}
    void finishTurn(boolean commit){
        draggingPage=false;settling=true;
        if(!ValueAnimator.areAnimatorsEnabled()){complete(commit);return;}
        settle=ValueAnimator.ofFloat(fraction,commit?1:0);settle.setDuration(automaticTurn?300:200);
        settle.addUpdateListener(a->{fraction=(Float)a.getAnimatedValue();overlay.invalidate();});
        settle.addListener(new AnimatorListenerAdapter(){@Override public void onAnimationEnd(Animator a){if(settle==a){settle=null;complete(commit);}}});settle.start();
    }
    void complete(boolean commit){
        Block b=targetBlock;int p=target;boolean auto=automaticTurn;
        release();settling=false;draggingPage=false;automaticTurn=false;
        if(commit&&b!=null&&p>=0&&r.bookPages()){
            if(auto){block=b;current=p;shownPos=-1;shownStart=-1;text.setText(pageText(b,p,true));}
            else{int start=b.pages.get(p);r.pageTurnTo(b.sentence(start),b.character(start));}
        }
        sync();
    }
    void cancelTurn(){
        ValueAnimator a=settle;settle=null;if(a!=null)a.cancel();
        draggingPage=settling=automaticTurn=false;eligible=false;release();
    }
    void release(){
        overlay.setVisibility(GONE);
        // Canvas display lists may still reference the old bitmap; let GC reclaim them.
        front=null;back=null;targetBlock=null;target=-1;
    }
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){super.onSizeChanged(w,h,oldw,oldh);cancelTurn();post(this::sync);}
    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info){
        super.onInitializeAccessibilityNodeInfo(info);info.setScrollable(true);
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
    }
    @Override public boolean performAccessibilityAction(int action,android.os.Bundle args){
        if(action==AccessibilityNodeInfo.ACTION_SCROLL_FORWARD||action==AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD){
            if(!settling&&prepare(action==AccessibilityNodeInfo.ACTION_SCROLL_FORWARD?1:-1)){finishTurn(true);return true;}
        }
        return super.performAccessibilityAction(action,args);
    }
    final class Fold extends View {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        Fold(){super(r);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);if(front==null||back==null)return;
            float w=getWidth(),h=getHeight(),f=fraction;
            c.drawBitmap(back,0,0,paint);
            c.save();if(direction<0){c.translate(w,0);c.scale(-1,1);}
            float edge=w*(1-f);
            c.save();c.clipRect(0,0,edge,h);
            if(direction<0){c.translate(w,0);c.scale(-1,1);}
            c.drawBitmap(front,0,0,paint);c.restore();
            float fold=Math.min(edge,Math.min(w-edge,w*.24f))*(float)Math.sin(Math.PI*Math.min(.999f,f));
            if(fold>1){
                Path shape=new Path();shape.moveTo(edge,0);shape.lineTo(edge-fold,0);shape.quadTo(edge-fold*.40f,h*.45f,edge-fold*.85f,h);shape.lineTo(edge,h);shape.close();
                c.save();c.clipPath(shape);
                int paper=PaperPatterns.BASE[r.pageTheme()];
                paint.setColor(paper);c.drawRect(edge-fold,0,edge,h,paint);
                paint.setShader(new LinearGradient(edge-fold,0,edge,0,new int[]{0x28000000,0x00ffffff,0x42ffffff,0x55000000},null,Shader.TileMode.CLAMP));
                c.drawRect(edge-fold,0,edge,h,paint);paint.setShader(null);c.restore();
                paint.setShader(new LinearGradient(edge,0,edge+Math.max(1,fold*.45f),0,0x55000000,0x00000000,Shader.TileMode.CLAMP));
                c.drawRect(edge,0,Math.min(w,edge+fold*.45f),h,paint);paint.setShader(null);
            }
            c.restore();
        }
    }
}

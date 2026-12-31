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
    final TextView text,rightText;
    final LinearLayout sheets;
    final Binding binding;
    final Fold overlay;
    Block block;
    int current=-1;
    Ref right;
    boolean spread;
    String styleKey="",bookKey="";
    int shownPos=-1,shownStart=-1,shownEnd=-1;boolean shownPlaying;
    boolean draggingPage,settling,eligible,automaticTurn;
    float downX,downY,fraction;
    long downTime;
    int direction,margin,vertical;
    Bitmap front,back,leafFront,leafBack;
    Block targetBlock;
    int target=-1;
    ValueAnimator settle;
    static final class Block {
        final int first;
        final int[] starts;
        final SpannableString content;
        final ArrayList<Integer> pages=new ArrayList<>();
        Block(int f,Narrator n){
            List<String> lines=n.lines;
            first=f;int count=Math.min(Reader.PAGE,lines.size()-f);starts=new int[count+1];
            StringBuilder b=new StringBuilder();
            List<int[]> headings=new ArrayList<>();
            for(int i=0;i<count;i++){
                if(i>0&&n.verseStart(f+i))b.append('\n');
                String heading=n.bookHeading(f+i);
                if(!heading.isEmpty()){
                    int start=b.length();b.append(heading);headings.add(new int[]{start,b.length()});b.append('\n');
                }
                starts[i]=b.length();b.append(n.displayLine(f+i));if(i+1<count)b.append('\n');
            }
            starts[count]=b.length();
            content=new SpannableString(b.toString());
            for(int[] heading:headings)content.setSpan(new android.text.style.StyleSpan(Typeface.BOLD),heading[0],heading[1],Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            for(int i=0;i<count;i++)BibleLabels.apply(content,starts[i],n,f+i);
            for(Chapters.Entry entry:n.chapters){
                int local=entry.position-first;
                if(entry.bible||local<0||local>=count)continue;
                String text=n.displayLine(entry.position);
                if(text.trim().equalsIgnoreCase(entry.title.trim()))
                    content.setSpan(new android.text.style.StyleSpan(Typeface.BOLD),starts[local],starts[local]+text.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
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
    static final class Ref {
        final Block b;final int p;
        Ref(Block b,int p){this.b=b;this.p=p;}
        boolean same(Ref other){return other!=null&&b.first==other.b.first&&p==other.p;}
    }
    PageBook(Reader r){
        super(r);this.r=r;
        sheets=new LinearLayout(r);sheets.setOrientation(LinearLayout.HORIZONTAL);
        text=new TextView(r);rightText=new TextView(r);
        sheets.addView(text,new LinearLayout.LayoutParams(0,-1,1));
        sheets.addView(rightText,new LinearLayout.LayoutParams(0,-1,1));rightText.setVisibility(GONE);
        addView(sheets,new FrameLayout.LayoutParams(-1,-1));
        binding=new Binding();addView(binding,new FrameLayout.LayoutParams(-1,-1));
        overlay=new Fold();addView(overlay,new FrameLayout.LayoutParams(-1,-1));overlay.setVisibility(GONE);
        for(TextView t:new TextView[]{text,rightText}){
            r.installWordSelection(t,0);
            t.setOnClickListener(v->{if(r.wordSelection==null&&r.focusedReading)r.focusReading();});
        }
        setFocusable(true);
    }
    boolean owns(TextView t){return t==text||t==rightText;}
    Ref left(){return block==null||current<0?null:new Ref(block,current);}
    Ref advance(Ref ref,int dir){
        if(ref==null)return null;
        int p=ref.p+dir;
        if(p>=0&&p<ref.b.pages.size())return new Ref(ref.b,p);
        int first=ref.b.first+dir*Reader.PAGE;
        if(first<0||first>=r.n.lines.size())return null;
        Block other=paginate(first);return new Ref(other,dir>0?0:other.pages.size()-1);
    }
    int sheetWidth(){return spread?Math.max(1,getWidth()/2):getWidth();}
    void display(Ref l){
        block=l.b;current=l.p;right=spread?advance(l,1):null;
        text.setText(pageText(l.b,l.p,true));
        if(spread)rightText.setText(right==null?"":pageText(right.b,right.p,true));
        binding.invalidate();
    }
    void resetAnchor(){shownPos=-1;shownStart=-1;}
    void configure(TextView t){
        float size=r.n.prefs.getInt("font",20);if(spread&&getWidth()<r.dp(600))size=Math.max(11,Math.min(size*.78f,19));
        t.setTextSize(size);t.setTypeface(r.readingFace(r.readerFont()));
        t.setTextColor(r.night?0xfff6eddf:0xff333b49);
        t.setGravity(Gravity.TOP|Gravity.START);t.setIncludeFontPadding(false);
        t.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE);
        t.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
        t.setJustificationMode(r.n.prefs.getBoolean("justifyText",false)?android.graphics.text.LineBreaker.JUSTIFICATION_MODE_INTER_WORD:android.graphics.text.LineBreaker.JUSTIFICATION_MODE_NONE);
        t.setLineSpacing(r.dp(r.n.prefs.getBoolean("spacing",false)?10:4),1.05f);
        t.setPadding(margin,vertical,margin,vertical);
        t.setBackground(r.paper());
    }
    StaticLayout layout(CharSequence s,int width){
        return StaticLayout.Builder.obtain(s,0,s.length(),text.getPaint(),width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false)
            .setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE)
            .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
            .setLineSpacing(text.getLineSpacingExtra(),text.getLineSpacingMultiplier())
            .setJustificationMode(text.getJustificationMode()).build();
    }
    Block paginate(int first){
        Block b=new Block(first,r.n);
        int width=Math.max(1,sheetWidth()-margin*2-1);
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
        spread=r.twoPages();
        margin=spread?Math.min(sheetWidth()/5,r.dp(getWidth()<r.dp(600)?12:r.n.prefs.getInt("readerMargin",16)+4)):Math.min(getWidth()/4,r.dp(r.n.prefs.getInt("readerMargin",16)+8));
        vertical=r.dp(spread?22:16);
        String key=getWidth()+":"+getHeight()+":"+spread+":"+margin+":"+r.readerFont()+":"+r.n.prefs.getInt("font",20)+":"+r.n.prefs.getBoolean("spacing",false)+":"+r.n.prefs.getBoolean("justifyText",false)+":"+r.pageTheme()+":"+r.paperIntensity()+":"+r.focusedReading;
        boolean changed=!key.equals(styleKey)||!r.n.id.equals(bookKey);
        if(changed){
            styleKey=key;bookKey=r.n.id;rightText.setVisibility(spread?VISIBLE:GONE);configure(text);configure(rightText);
            block=null;right=null;current=-1;binding.invalidate();
        }
        int first=r.n.pos/Reader.PAGE*Reader.PAGE;
        Block next=block!=null&&block.first==first?block:right!=null&&right.b.first==first?right.b:paginate(first);
        int at=next.pageAt(offsetForPosition(next));Ref wanted=new Ref(next,at),old=left();
        boolean already=wanted.same(old)||spread&&wanted.same(right);
        Ref l=wanted;
        if(already)l=old;
        else if(spread){
            if(old!=null&&right!=null&&wanted.same(advance(right,1)))l=wanted;
            else if(at%2==1)l=new Ref(next,at-1);
        }
        if(!changed&&!already&&old!=null&&r.n.playing&&!r.showingHome&&isShown()&&r.tracking&&ValueAnimator.areAnimatorsEnabled()&&shownPos>=0&&r.n.pos>=shownPos&&r.n.pos<=shownPos+1){
            if(prepareTarget(l.b,l.p,1)){automaticTurn=true;finishTurn(true);return;}
        }
        if(!already||shownPos!=r.n.pos||shownStart!=r.n.start||shownEnd!=r.n.end||shownPlaying!=r.n.playing||changed){
            shownPos=r.n.pos;shownStart=r.n.start;shownEnd=r.n.end;shownPlaying=r.n.playing;display(l);
        }
    }
    CharSequence pageText(Block b,int p,boolean highlight){
        int start=b.pages.get(p),end=b.end(p);
        SpannableString s=new SpannableString(b.content.subSequence(start,end));
        if(highlight&&r.n.playing&&r.n.pos>=b.first&&r.n.pos<b.first+b.starts.length-1){
            int local=r.n.pos-b.first;
            r.highlight(s,b.starts[local]-start,r.n.lines.get(r.n.pos).length());
        }
        return s;
    }
    int sentenceAt(TextView view,int selection){
        Ref ref=view==rightText?right:left();
        if(ref==null)return r.n.pos;
        return ref.b.sentence(ref.b.pages.get(ref.p)+Math.max(0,selection));
    }
    boolean prepare(int dir){
        Ref l=left();if(l==null||r.wordSelection!=null)return false;
        Ref next=advance(l,dir);
        if(spread){
            if(dir>0)next=advance(right,1);
            else if(next!=null){Ref earlier=advance(next,-1);if(earlier!=null)next=earlier;}
        }
        return next!=null&&prepareTarget(next.b,next.p,dir);
    }
    void previewSheet(Canvas canvas,Ref ref,int x,int width){
        TextView preview=new TextView(r);configure(preview);preview.setText(ref==null?"":pageText(ref.b,ref.p,false));
        preview.measure(MeasureSpec.makeMeasureSpec(width,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(getHeight(),MeasureSpec.EXACTLY));preview.layout(0,0,width,getHeight());
        canvas.save();canvas.translate(x,0);preview.draw(canvas);canvas.restore();
    }
    boolean prepareTarget(Block next,int at,int dir){
        targetBlock=next;target=at;direction=dir;
        try{
            front=Bitmap.createBitmap(getWidth(),getHeight(),Bitmap.Config.ARGB_8888);
            sheets.draw(new Canvas(front));
            back=Bitmap.createBitmap(getWidth(),getHeight(),Bitmap.Config.ARGB_8888);
            Canvas canvas=new Canvas(back);Ref ref=new Ref(next,at);
            if(spread){int half=getWidth()/2;previewSheet(canvas,ref,0,half);previewSheet(canvas,advance(ref,1),half,getWidth()-half);
                int a=dir>0?half:0,b=dir>0?0:half;
                leafFront=Bitmap.createBitmap(front,a,0,dir>0?getWidth()-half:half,getHeight());
                leafBack=Bitmap.createBitmap(back,b,0,dir>0?half:getWidth()-half,getHeight());
            }
            else previewSheet(canvas,ref,0,getWidth());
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
                    eligible=false;if(prepare(dx<0?1:-1)){draggingPage=true;fraction=dragFraction(e.getX());overlay.invalidate();return true;}
                }
                break;
            default:break;
        }
        return false;
    }
    float dragFraction(float x){return PageTurnGeometry.drag(direction,downX,x,getWidth(),spread);}
    @Override public boolean onTouchEvent(MotionEvent e){
        if(settling)return true;
        if(!draggingPage){
            if(e.getActionMasked()==MotionEvent.ACTION_UP){performClick();if(r.focusedReading)r.focusReading();}
            return true;
        }
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_MOVE:
                fraction=dragFraction(e.getX());overlay.invalidate();return true;
            case MotionEvent.ACTION_UP:
                fraction=dragFraction(e.getX());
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
        settle=ValueAnimator.ofFloat(fraction,commit?1:0);
        int duration=spread?(automaticTurn?540:420):(automaticTurn?300:200);
        settle.setDuration(Math.max(90,Math.round(duration*Math.abs((commit?1f:0f)-fraction))));
        settle.setInterpolator(new android.view.animation.DecelerateInterpolator(1.3f));
        settle.addUpdateListener(a->{fraction=(Float)a.getAnimatedValue();overlay.invalidate();});
        settle.addListener(new AnimatorListenerAdapter(){@Override public void onAnimationEnd(Animator a){if(settle==a){settle=null;complete(commit);}}});settle.start();
    }
    void complete(boolean commit){
        Block b=targetBlock;int p=target;boolean auto=automaticTurn;
        release();settling=false;draggingPage=false;automaticTurn=false;
        if(commit&&b!=null&&p>=0&&r.bookPages()){
            if(auto){shownPos=-1;shownStart=-1;display(new Ref(b,p));}
            else{display(new Ref(b,p));int start=b.pages.get(p);r.pageTurnTo(b.sentence(start),b.character(start));}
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
        front=null;back=null;leafFront=null;leafBack=null;targetBlock=null;target=-1;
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
    // Binding and page edges are decoration; text stays selectable in both columns.
    final class Binding extends View {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        Binding(){super(r);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);setClickable(false);}
        @Override protected void onDraw(Canvas c){if(r.n==null)return;drawBinding(c,paint,spread);}
    }
    void drawBinding(Canvas c,Paint p,boolean two){
        float w=getWidth(),h=getHeight(),edge=r.dp(5),mid=w/2;
        p.setShader(new LinearGradient(0,0,edge,0,0x50000000,0x00000000,Shader.TileMode.CLAMP));c.drawRect(0,0,edge,h,p);
        p.setShader(new LinearGradient(w-edge,0,w,0,0x00000000,0x50000000,Shader.TileMode.CLAMP));c.drawRect(w-edge,0,w,h,p);p.setShader(null);
        if(two){
            float gutter=r.dp(11);p.setShader(new LinearGradient(mid-gutter,0,mid+gutter,0,new int[]{0x00000000,0x4f000000,0x8c000000,0x44000000,0x00000000},null,Shader.TileMode.CLAMP));
            c.drawRect(mid-gutter,0,mid+gutter,h,p);p.setShader(null);
            p.setColor(0x44000000);c.drawRect(mid-.7f,0,mid+.7f,h,p);
        }
        if(!r.focusedReading){
            p.setStrokeWidth(.6f);p.setColor(0x33000000);
            for(int k=1;k<4;k++){float x=r.dp(k);c.drawLine(x,0,x,h,p);c.drawLine(w-x,0,w-x,h,p);}
        }
        p.setColor(Color.WHITE);
    }
    final class Fold extends View {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        Fold(){super(r);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);if(front==null||back==null)return;
            float w=getWidth(),h=getHeight(),f=fraction;
            if(spread){drawSpread(c,w,h,f);return;}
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
        void half(Canvas c,Bitmap image,boolean right,float x0,float x1,float h){
            int mid=image.getWidth()/2;
            Rect src=right?new Rect(mid,0,image.getWidth(),image.getHeight()):new Rect(0,0,mid,image.getHeight());
            c.drawBitmap(image,src,new RectF(x0,0,x1,h),paint);
        }
        // A curved leaf mesh. Its spine edge never moves, the opposite edge rotates
        // through 180 degrees, and the reverse side contains the actual next page.
        static final int COLS=24,ROWS=10;
        final float[] vertices=new float[(COLS+1)*(ROWS+1)*2];
        void leaf(Canvas c,Bitmap image,boolean onRight,float w,float h,float f){
            if(image==null)return;
            float mid=w/2f,extent=PageTurnGeometry.extent(w,f);
            if(extent<.5f)return;
            int k=0;
            for(int y=0;y<=ROWS;y++)for(int x=0;x<=COLS;x++){
                float u=x/(float)COLS,v=y/(float)ROWS;
                vertices[k++]=PageTurnGeometry.x(w,f,onRight,u);
                vertices[k++]=PageTurnGeometry.y(h,f,onRight,u,v);
            }
            paint.setColor(Color.WHITE);paint.setShader(null);
            c.drawBitmapMesh(image,COLS,ROWS,vertices,0,null,0,paint);
            // Clip lighting to the curved sheet, not to the stationary pages.
            Path shape=new Path();
            for(int x=0;x<=COLS;x++){float px=vertices[x*2],py=vertices[x*2+1];if(x==0)shape.moveTo(px,py);else shape.lineTo(px,py);}
            for(int y=1;y<=ROWS;y++){int i=(y*(COLS+1)+COLS)*2;shape.lineTo(vertices[i],vertices[i+1]);}
            for(int x=COLS-1;x>=0;x--){int i=(ROWS*(COLS+1)+x)*2;shape.lineTo(vertices[i],vertices[i+1]);}
            for(int y=ROWS-1;y>0;y--){int i=y*(COLS+1)*2;shape.lineTo(vertices[i],vertices[i+1]);}shape.close();
            float x0=onRight?mid:mid-extent,x1=onRight?mid+extent:mid;
            float phase=PageTurnGeometry.phase(f);
            int dark=((int)(75*phase))<<24,light=(((int)(34*phase))<<24)|0xffffff;
            paint.setShader(new LinearGradient(x0,0,x1,0,new int[]{dark,light,0x00000000,dark},null,Shader.TileMode.CLAMP));
            c.drawPath(shape,paint);paint.setShader(null);
        }
        void drawSpread(Canvas c,float w,float h,float f){
            float mid=w/2f;
            paint.setColor(Color.WHITE);paint.setShader(null);
            if(f<=0){c.drawBitmap(front,0,0,paint);drawBinding(c,paint,true);return;}
            if(f>=1){c.drawBitmap(back,0,0,paint);drawBinding(c,paint,true);return;}
            // Under the moving leaf: the old stationary page and the newly exposed page.
            if(direction>0){half(c,front,false,0,mid,h);half(c,back,true,mid,w,h);}
            else{half(c,back,false,0,mid,h);half(c,front,true,mid,w,h);}
            drawBinding(c,paint,true);
            boolean onRight=direction>0?f<.5f:f>=.5f;
            float extent=PageTurnGeometry.extent(w,f),phase=PageTurnGeometry.phase(f);
            float edge=mid+(onRight?extent:-extent),shadow=Math.min(mid*.18f,r.dp(30))*phase;
            if(shadow>.5f){
                float x0=onRight?edge:edge-shadow,x1=onRight?edge+shadow:edge;
                int dark=((int)(80*phase))<<24;
                paint.setShader(new LinearGradient(x0,0,x1,0,onRight?dark:0x00000000,onRight?0x00000000:dark,Shader.TileMode.CLAMP));
                c.drawRect(Math.max(0,x0),0,Math.min(w,x1),h,paint);paint.setShader(null);
            }
            leaf(c,f<.5f?leafFront:leafBack,onRight,w,h,f);
        }
    }
}

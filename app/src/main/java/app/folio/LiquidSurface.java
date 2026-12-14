package app.folio;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import java.util.*;

/** A local backdrop material: only the sibling scrolling view is sampled.
 *  Small, blurred bitmaps are transient and never saved or sent anywhere.
 *  Navigation and playback controls remain sharp and independently accessible.
 */
final class LiquidSurface extends Drawable {
    static final String TAG="folio-live-glass";
    final Reader r;final Themes.Theme theme;final float radius;
    final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    final RectF rect=new RectF(),expanded=new RectF();final Path clip=new Path(),rim=new Path();
    Bitmap image;int[] pixels,work;
    LiquidSurface(Reader r){this.r=r;theme=Themes.current();radius=r.dp(GlassUI.radius(theme,32));}
    @Override public void draw(Canvas canvas){
        rect.set(getBounds());if(rect.isEmpty())return;
        float corner=Math.min(radius,rect.height()/2);
        clip.reset();clip.addRoundRect(rect,corner,corner,Path.Direction.CW);
        int saved=canvas.save();canvas.clipPath(clip);
        paint.setStyle(Paint.Style.FILL);paint.setShader(null);paint.setColor(theme.surface);canvas.drawRect(rect,paint);
        if(image!=null&&!image.isRecycled()){
            paint.setColor(Color.WHITE);canvas.drawBitmap(image,null,rect,paint);
            // Mild edge magnification, clipped to the glass rim, rather than blurring controls.
            float edge=r.dp(5);rim.reset();rim.setFillType(Path.FillType.EVEN_ODD);rim.addRoundRect(rect,corner,corner,Path.Direction.CW);
            RectF inner=new RectF(rect);inner.inset(edge,edge);
            if(!inner.isEmpty())rim.addRoundRect(inner,Math.max(0,corner-edge),Math.max(0,corner-edge),Path.Direction.CW);
            int ring=canvas.save();canvas.clipPath(rim);expanded.set(rect);expanded.inset(-edge,-edge);canvas.drawBitmap(image,null,expanded,paint);canvas.restoreToCount(ring);
        }
        // Retain readable dark labels even when underlying content is dark.
        int tint=Math.max(55,Math.min(92,theme.opacity-12));
        paint.setColor(GlassUI.alpha(theme.surface,tint));canvas.drawRect(rect,paint);
        paint.setShader(new LinearGradient(rect.left,rect.top,rect.left,rect.bottom,new int[]{0x65ffffff,0x10ffffff,0x00ffffff,0x300e293d},new float[]{0,.22f,.70f,1},Shader.TileMode.CLAMP));
        canvas.drawRect(rect,paint);paint.setShader(null);
        canvas.restoreToCount(saved);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(Math.max(1,r.dp(1)));
        RectF outline=new RectF(rect);outline.inset(.75f,.75f);
        paint.setShader(new LinearGradient(rect.left,rect.top,rect.right,rect.bottom,new int[]{0xfaffffff,0x70ffffff,0xb9ffffff,0x56617282},new float[]{0,.36f,.65f,1},Shader.TileMode.CLAMP));
        canvas.drawRoundRect(outline,corner,corner,paint);paint.setShader(null);paint.setStyle(Paint.Style.FILL);
    }
    @Override public void getOutline(Outline o){o.setRoundRect(getBounds(),Math.min(radius,getBounds().height()/2f));}
    @Override public void setAlpha(int alpha){}
    @Override public void setColorFilter(ColorFilter filter){}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    void release(){if(image!=null){image.recycle();image=null;}pixels=null;work=null;}
    void sample(ScrollView source,View target){
        if(!source.isShown()||!target.isShown()||target.getWidth()<2||target.getHeight()<2)return;
        int w=Math.max(2,Math.min(200,(target.getWidth()+5)/6)),h=Math.max(2,Math.min(120,(target.getHeight()+5)/6));
        if(image==null||image.getWidth()!=w||image.getHeight()!=h){release();image=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);pixels=new int[w*h];work=new int[w*h];}
        int[] a=new int[2],b=new int[2];source.getLocationInWindow(a);target.getLocationInWindow(b);
        Canvas c=new Canvas(image);image.eraseColor(theme.surface);
        c.scale(w/(float)target.getWidth(),h/(float)target.getHeight());
        c.translate(a[0]-b[0],a[1]-b[1]);c.clipRect(0,0,source.getWidth(),source.getHeight());
        c.translate(-source.getScrollX(),-source.getScrollY());
        try{source.draw(c);}catch(RuntimeException unsupported){image.eraseColor(theme.surface);}
        image.getPixels(pixels,0,w,0,0,w,h);blur(pixels,work,w,h,3);blur(pixels,work,w,h,3);
        image.setPixels(pixels,0,w,0,0,w,h);invalidateSelf();
    }
    static void blur(int[] p,int[] tmp,int w,int h,int radius){
        int n=radius*2+1;
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            int rr=0,gg=0,bb=0;for(int k=-radius;k<=radius;k++){int v=p[y*w+Math.max(0,Math.min(w-1,x+k))];rr+=Color.red(v);gg+=Color.green(v);bb+=Color.blue(v);}
            tmp[y*w+x]=Color.rgb(rr/n,gg/n,bb/n);
        }
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            int rr=0,gg=0,bb=0;for(int k=-radius;k<=radius;k++){int v=tmp[Math.max(0,Math.min(h-1,y+k))*w+x];rr+=Color.red(v);gg+=Color.green(v);bb+=Color.blue(v);}
            p[y*w+x]=Color.rgb(rr/n,gg/n,bb/n);
        }
    }
    static void collect(View v,ArrayList<View> out){
        if(TAG.equals(v.getTag()))out.add(v);
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)collect(g.getChildAt(i),out);}
    }
    /** Overlay the footer on its scroll sibling, retaining bottom padding for the last item. */
    static void mount(Reader r,LinearLayout root,ScrollView source,View footer){
        if(!GlassUI.enabled()||!GlassUI.blur()||source.getParent()!=root||footer.getParent()!=root)return;
        int index=root.indexOfChild(source);ViewGroup.LayoutParams old=source.getLayoutParams();
        root.removeView(footer);root.removeView(source);
        FrameLayout frame=new FrameLayout(r);frame.setClipChildren(false);frame.setClipToPadding(false);
        root.addView(frame,index,old);frame.addView(source,new FrameLayout.LayoutParams(-1,-1));
        FrameLayout.LayoutParams fp=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);
        fp.setMargins(r.dp(6),0,r.dp(6),r.dp(6));frame.addView(footer,fp);
        int left=source.getPaddingLeft(),top=source.getPaddingTop(),right=source.getPaddingRight(),bottom=source.getPaddingBottom();
        source.setClipToPadding(false);
        Runnable reserve=()->{int need=bottom+(footer.getVisibility()==View.GONE?0:footer.getHeight()+r.dp(10));if(source.getPaddingBottom()!=need)source.setPadding(left,top,right,need);};
        footer.addOnLayoutChangeListener((v,a,b,c,d,e,f,g,h)->reserve.run());frame.addOnLayoutChangeListener((v,a,b,c,d,e,f,g,h)->reserve.run());
        ArrayList<View> targets=new ArrayList<>();collect(footer,targets);ArrayList<LiquidSurface> materials=new ArrayList<>();
        for(View target:targets){LiquidSurface material=new LiquidSurface(r);target.setBackground(material);target.setElevation(GlassUI.shadows()?r.dp(8):0);materials.add(material);}
        // No bitmap captures when the window is not drawing. Cap refresh to ~15 fps while scrolling.
        ViewTreeObserver.OnPreDrawListener listener=new ViewTreeObserver.OnPreDrawListener(){
            long last;int lastY=Integer.MIN_VALUE,lastW=-1,lastH=-1;
            public boolean onPreDraw(){
                if(!frame.isShown()||!footer.isShown())return true;
                long now=SystemClock.uptimeMillis();boolean changed=source.getScrollY()!=lastY||frame.getWidth()!=lastW||footer.getHeight()!=lastH;
                if(now-last<(changed?65:600))return true;
                last=now;lastY=source.getScrollY();lastW=frame.getWidth();lastH=footer.getHeight();
                for(int i=0;i<targets.size();i++)materials.get(i).sample(source,targets.get(i));
                return true;
            }
        };
        frame.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View v){v.getViewTreeObserver().addOnPreDrawListener(listener);}
            public void onViewDetachedFromWindow(View v){if(v.getViewTreeObserver().isAlive())v.getViewTreeObserver().removeOnPreDrawListener(listener);for(LiquidSurface m:materials)m.release();}
        });
        if(frame.isAttachedToWindow())frame.getViewTreeObserver().addOnPreDrawListener(listener);
        frame.post(reserve);
    }
}

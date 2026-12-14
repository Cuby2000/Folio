package app.folio;

import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import static app.folio.Reader.*;

final class Controls {
    static EditText input(Reader r){
        EditText field=new EditText(r);
        field.setBackground(r.round(MINT,24));field.setTypeface(r.regular);
        field.setTextColor(INK);field.setHintTextColor(MUTED);field.setTextSize(16);
        field.setMinHeight(r.dp(50));r.pad(field,14,12);
        return field;
    }
    static Switch toggle(Reader r){
        Switch sw=new Switch(r);sw.setShowText(false);sw.setBackgroundColor(Color.TRANSPARENT);
        sw.setSwitchMinWidth(r.dp(46));sw.setSwitchPadding(r.dp(12));
        GradientDrawable thumb=r.round(Color.WHITE,20);thumb.setSize(r.dp(18),r.dp(18));
        sw.setThumbDrawable(new InsetDrawable(thumb,r.dp(3)));sw.setThumbTintList(null);
        GradientDrawable track=r.round(INK,22);track.setSize(r.dp(48),r.dp(24));
        sw.setTrackDrawable(track);sw.setSplitTrack(false);
        sw.setTrackTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked},{}},new int[]{GlassUI.enabled()?GlassUI.GREEN:ORANGE,0xff939ca7}));
        return sw;
    }
    static void slider(Reader r,SeekBar bar){
        GradientDrawable track=r.round(0xffd9dfe6,6),fill=r.round(GlassUI.enabled()?GlassUI.GREEN:ORANGE,6);

        LayerDrawable layers=new LayerDrawable(new Drawable[]{track,new ClipDrawable(fill,Gravity.LEFT,ClipDrawable.HORIZONTAL)});
        for(int i=0;i<2;i++){
            layers.setLayerHeight(i,r.dp(6));
            layers.setLayerGravity(i,Gravity.CENTER_VERTICAL|Gravity.FILL_HORIZONTAL);
        }
        layers.setId(0,android.R.id.background);layers.setId(1,android.R.id.progress);

        bar.setProgressDrawable(layers);bar.setBackgroundColor(Color.TRANSPARENT);
        GradientDrawable thumb=r.round(GlassUI.enabled()?GlassUI.GREEN:ORANGE,16);thumb.setStroke(r.dp(3),Color.WHITE);thumb.setSize(r.dp(20),r.dp(20));
        bar.setThumb(thumb);bar.setThumbOffset(r.dp(10));bar.setSplitTrack(false);
        r.pad(bar,10,0);
    }
    static final class Meter extends View {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        final int accent,base;
        int max=100,progress;
        boolean busy;
        Meter(Reader r,boolean dark){
            super(r);accent=dark?0xffffbc96:ORANGE;base=dark?0xff47566b:0xffdee3ea;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        void setMax(int value){max=Math.max(1,value);invalidate();}
        void setProgress(int value){progress=value;invalidate();}
        void setIndeterminate(boolean value){busy=value;invalidate();}
        protected void onDraw(Canvas c){
            float width=getWidth(),y=getHeight()/2f,h=Math.min(y,getResources().getDisplayMetrics().density*3);
            p.setColor(base);c.drawRoundRect(0,y-h,width,y+h,h,h,p);
            p.setColor(accent);
            if(busy){
                float left=(float)(.34*(1+Math.sin(android.os.SystemClock.uptimeMillis()*.004)))*width;
                c.drawRoundRect(left,y-h,left+.32f*width,y+h,h,h,p);postInvalidateOnAnimation();
            }else c.drawRoundRect(0,y-h,width*Math.min(1f,(float)progress/max),y+h,h,h,p);
        }
    }
}

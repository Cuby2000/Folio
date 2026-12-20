package app.folio;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

/** A quiet, decorative activity indicator, never a waveform or a progress estimate. */
final class ActivityPulse extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int color;
    private boolean active;
    ActivityPulse(Reader r){
        super(r);color=GlassUI.accent();
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setVisibility(GONE);
    }
    void active(boolean value){
        if(active==value)return;
        active=value;setVisibility(value?VISIBLE:GONE);invalidate();
    }
    private boolean moving(){return active&&isAttachedToWindow()&&isShown()&&getWindowVisibility()==VISIBLE&&hasWindowFocus()&&FolioMotion.enabled();}
    @Override public void onVisibilityAggregated(boolean visible){super.onVisibilityAggregated(visible);if(visible&&active)invalidate();}
    @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(focused&&active)invalidate();}
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        if(!active)return;
        boolean animate=moving();
        float phase=(SystemClock.uptimeMillis()%1800L)/1800f;
        float width=getWidth(),height=getHeight();
        for(int i=0;i<3;i++){
            float wave=animate?(float)(.5+.5*Math.sin(2*Math.PI*(phase-i*.19))):.7f;
            float radius=Math.min(width/9f,height/5f)*(.66f+.34f*wave);
            paint.setColor(color);paint.setAlpha((int)(110+145*wave));
            canvas.drawCircle(width*(i+1)/4f,height*.5f,radius,paint);
        }
        if(animate)postInvalidateDelayed(48);
    }
}

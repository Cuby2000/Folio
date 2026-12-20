package app.folio;

import android.graphics.*;
import android.view.View;

/** Each column describes a group of consecutive sentences. Filled height is its saved fraction. */
final class GenerationMap extends View {
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    final int gold,muted;
    GenerationCoverage coverage;
    int total=0,position=-1,processing=-1;
    GenerationMap(Reader r){super(r);gold=GlassUI.accent();muted=Reader.MUTED;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
    void update(GenerationCoverage data,int count,int cursor,int active){
        if(data==coverage&&count==total&&cursor==position&&active==processing)return;
        coverage=data;total=count;position=cursor;processing=active;invalidate();
    }
    @Override public void onVisibilityAggregated(boolean visible){super.onVisibilityAggregated(visible);if(visible)invalidate();}
    @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(focused)invalidate();}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        float w=getWidth(),h=getHeight(),dp=getResources().getDisplayMetrics().density;
        if(w<=0||h<=0)return;
        int bins=coverage==null?48:coverage.blocks.length;
        float pitch=w/bins,gap=Math.min(dp*2,pitch*.28f),bottom=h-dp*5,top=dp*5;
        float radius=Math.min(dp*2,(pitch-gap)/2);
        int pending=(muted&0xffffff)|0x30000000;
        for(int i=0;i<bins;i++){
            float left=i*pitch+gap/2,right=(i+1)*pitch-gap/2;
            p.setColor(pending);c.drawRoundRect(left,top,right,bottom,radius,radius,p);
            float fraction=coverage==null?0:coverage.blocks[i];
            if(fraction>0){p.setColor(gold);c.drawRoundRect(left,Math.max(top,bottom-(bottom-top)*fraction),right,bottom,radius,radius,p);}
        }
        if(total>0&&processing>=0&&processing<total){
            int bin=Math.min(bins-1,(int)((long)processing*bins/total));float x=(bin+.5f)*pitch;
            boolean animate=isShown()&&getWindowVisibility()==VISIBLE&&hasWindowFocus()&&FolioMotion.enabled();
            if(animate){float wave=(float)(.5+.5*Math.sin(2*Math.PI*(android.os.SystemClock.uptimeMillis()%1600L)/1600.0));p.setColor(gold);p.setAlpha((int)(35+55*(1-wave)));c.drawCircle(x,dp*2.5f,dp*(2+wave*2),p);postInvalidateDelayed(48);}
            p.setColor(gold);c.drawCircle(x,dp*2.5f,dp*1.7f,p);
        }
        if(total>0&&position>=0&&position<total){
            float x=Math.min(w-dp,Math.max(dp,((position+.5f)/total)*w));
            p.setColor(Reader.INK);p.setStrokeWidth(dp*1.5f);c.drawLine(x,0,x,h,p);
        }
    }
}

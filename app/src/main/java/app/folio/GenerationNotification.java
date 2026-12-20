package app.folio;

import android.graphics.*;
import android.widget.RemoteViews;
import android.app.PendingIntent;
import java.util.Locale;

/** A compact expanded notification made from saved audio, not simulated animation. */
final class GenerationNotification {
    static RemoteViews expanded(Narrator n,QwenJob job,PendingIntent open,boolean sameEdition){
        GenerationCoverage c=job.coverage(48);
        int total=job.recording.total;
        int done=Math.max(0,Math.min(total,job.completed));
        int pos=sameEdition?n.pos:-1;
        long ready=sameEdition?c.readyFrom(pos,n.elapsedMs()):0;
        RemoteViews view=new RemoteViews(n.getPackageName(),R.layout.generation_notification);
        view.setTextViewText(R.id.generation_book,job.recording.title);
        view.setTextViewText(R.id.generation_percent,String.format(Locale.ROOT,"%.1f%%",100.0*done/Math.max(1,total)));
        view.setTextViewText(R.id.generation_count,done+" / "+total+" "+Ui.t("sentences saved"));
        view.setProgressBar(R.id.generation_bar,Math.max(1,total),done,false);
        view.setImageViewBitmap(R.id.generation_map,bitmap(c,total,pos,job.processing));
        view.setTextViewText(R.id.generation_times,Ui.t("Audio saved")+"  "+AudioTimeline.clock(c.millis[c.millis.length-1])+(sameEdition?"    ·    "+Ui.t("Ready from here")+"  "+AudioTimeline.clock(ready):""));
        view.setTextViewText(R.id.generation_activity,job.canceled?Ui.t("Stopping…"):job.processing>=0?Ui.t("Processing sentence")+" "+(job.processing+1)+" / "+total+" · "+job.estimate():Ui.t("Checking saved audio…")+" · "+job.estimate());
        view.setOnClickPendingIntent(R.id.generation_content,open);
        return view;
    }
    static Bitmap bitmap(GenerationCoverage coverage,int total,int position,int processing){
        int w=480,h=32;Bitmap result=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(result);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        int bins=coverage.blocks.length;float pitch=w/(float)bins;
        for(int i=0;i<bins;i++){
            float left=i*pitch+1,right=(i+1)*pitch-1;
            p.setColor(0xff777777);canvas.drawRoundRect(left,6,right,h-3,2,2,p);
            float fraction=coverage.blocks[i];
            if(fraction>0){p.setColor(0xffd4b581);canvas.drawRoundRect(left,Math.max(6,h-3-(h-9)*fraction),right,h-3,2,2,p);}
        }
        if(total>0&&processing>=0&&processing<total){float x=(Math.min(bins-1,(int)((long)processing*bins/total))+.5f)*pitch;p.setColor(0xffd4b581);canvas.drawCircle(x,2.5f,2.5f,p);}
        if(total>0&&position>=0&&position<total){float x=Math.max(2,Math.min(w-2,(position+.5f)*w/total));p.setColor(0xff222222);p.setStrokeWidth(4);canvas.drawLine(x,0,x,h,p);p.setColor(0xffffffff);p.setStrokeWidth(2);canvas.drawLine(x,0,x,h,p);}
        return result;
    }
}

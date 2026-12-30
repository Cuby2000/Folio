package app.folio;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Build;
import android.text.Spannable;
import android.text.Spanned;
import android.text.style.ReplacementSpan;

/** Draw reference labels without shifting selections or word offsets. */
final class BibleLabels extends ReplacementSpan {
    private final String label;
    private final boolean chapter;

    private BibleLabels(int number){
        chapter=number<0;
        label=chapter?Reader.tr("Chapter ","Capítulo ","Capitolul ","Chapitre ")+(-number):Integer.toString(number);
        if(Build.VERSION.SDK_INT>=30)setContentDescription(label);
    }

    static void apply(Spannable text,int offset,Narrator narrator,int sentence){
        for(BibleVerses.Label label:narrator.bible.labels(narrator.sourceIndex(sentence))){
            int from=offset+label.from,to=offset+label.to;
            if(from>=0&&to<=text.length())text.setSpan(new BibleLabels(label.number),from,to,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }

    private Paint style(Paint source){
        Paint paint=new Paint(source);
        paint.setTextSize(source.getTextSize()*(chapter?1.04f:.68f));
        paint.setTypeface(chapter?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);
        paint.setAlpha(Math.round(source.getAlpha()*(chapter?.95f:.66f)));
        return paint;
    }

    @Override public int getSize(Paint paint,CharSequence text,int start,int end,Paint.FontMetricsInt metrics){
        return (int)Math.ceil(style(paint).measureText(label));
    }

    @Override public void draw(Canvas canvas,CharSequence text,int start,int end,float x,int top,int baseline,int bottom,Paint paint){
        canvas.drawText(label,x,baseline-(chapter?0:paint.getTextSize()*.11f),style(paint));
    }
}

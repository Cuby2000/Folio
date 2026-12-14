package app.folio;

import android.graphics.*;
import android.view.View;

/** Original jacket for Meditations, drawn in a 100 x 144 coordinate system. */
final class FeaturedCover extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    FeaturedCover(Reader r){super(r);}
    private void rect(Canvas c,float x,float y,float w,float h,int color){
        paint.setColor(color);c.drawRect(x,y,x+w,y+h,paint);
    }
    protected void onDraw(Canvas c){
        c.scale(getWidth()/100f,getHeight()/144f);
        Path clip=new Path();clip.addRoundRect(0,0,100,144,5,5,Path.Direction.CW);c.clipPath(clip);
        int cream=0xffffe0b0,mid=0xffce7053,navy=0xff233651;
        c.drawColor(cream);
        paint.setColor(0xffe75e3c);c.drawCircle(57,52,31,paint);
        paint.setColor(0xffed9864);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(.7f);
        for(int radius=35;radius<65;radius+=5)c.drawCircle(57,52,radius,paint);
        paint.setStyle(Paint.Style.FILL);
        for(int i=0;i<3;i++){
            int x=7+33*i,y=46+i*18;
            rect(c,x+4,y+9,20,112,navy);
            rect(c,x,y,28,4,navy);rect(c,x+2,y+5,24,4,navy);
            rect(c,x+6,y+11,2,100,mid);
            for(int j=0;j<3;j++)rect(c,x+11+j*4,y+11,1,100,0xff6e6a7d);
        }
        rect(c,0,125,100,19,navy);rect(c,0,125,100,2,cream);
        rect(c,0,131,100,1,mid);rect(c,0,136,100,1,mid);
        rect(c,0,0,6,144,0x38000000);rect(c,6,0,1,144,0x60ffffff);
    }
}

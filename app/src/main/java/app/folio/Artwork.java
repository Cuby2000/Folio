package app.folio;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.util.Random;

/** Small landscape prints, stable across renames. */
final class Artwork extends View {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int seed;
    private static final int[][] palettes={
        {0xfff5c59c,0xffef603c,0xffaa5050,0xff5c3953,0xff20243d},
        {0xff233851,0xffffde9d,0xff668e96,0xff335b6c,0xff102336},
        {0xffeddcbe,0xffea7956,0xff849784,0xff376463,0xff163d40},
        {0xfff6d6ac,0xfffff3cc,0xffdb8c56,0xffa64e3e,0xff542838},
        {0xffbbb8dd,0xffffe2b6,0xff7975ab,0xff4a467f,0xff272649}
    };
    Artwork(Context c,String id){super(c);seed=id.hashCode();}
    protected void onDraw(Canvas c){
        c.scale(getWidth()/72f,getHeight()/100f);
        Random rand=new Random(seed);
        int[] colors=palettes[Math.floorMod(seed,palettes.length)];
        Path mask=new Path();mask.addRoundRect(0,0,72,100,4,4,Path.Direction.CW);c.clipPath(mask);
        c.drawColor(colors[0]);
        p.setColor(colors[1]);c.drawCircle(22+rand.nextInt(30),28+rand.nextInt(12),16,p);
        for(int i=0;i<3;i++){
            Path ridge=new Path();ridge.moveTo(-1,101);
            for(int x=-1;x<90;x+=12)ridge.lineTo(x,32+i*16+rand.nextInt(23));
            ridge.lineTo(90,101);ridge.close();p.setColor(colors[i+2]);c.drawPath(ridge,p);
        }
        p.setColor(0x66ffefc9);
        for(int i=0;i<14;i++){
            int x=rand.nextInt(67),y=86+rand.nextInt(14);c.drawRect(x,y,x+3+rand.nextInt(9),y+.5f,p);
        }
        p.setColor(0x36000000);c.drawRect(0,0,6,100,p);
        p.setColor(0x4affffff);c.drawRect(6,0,7,100,p);
    }
}

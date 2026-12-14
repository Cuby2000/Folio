package app.folio;

import android.content.Context;
import android.graphics.*;
import android.widget.FrameLayout;

final class Artwork extends FrameLayout {
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    Artwork(Context c){super(c);setWillNotDraw(false);}
    void shape(Canvas c,int color,float... points){
        Path path=new Path();
        path.moveTo(points[0],points[1]);
        for(int i=2;i<points.length;i+=2)path.lineTo(points[i],points[i+1]);
        path.close();
        p.setColor(color);c.drawPath(path,p);
    }
    protected void onDraw(Canvas c){
        float w=getWidth(),h=getHeight(),r=getResources().getDisplayMetrics().density*19;
        Path border=new Path(); border.addRoundRect(0,0,w,h,r,r,Path.Direction.CW);
        c.clipPath(border);
        c.drawColor(0xfff9dfbd);
        c.scale(w/340,h/142);
        p.setColor(0xfff99860);c.drawCircle(265,65,38,p);
        shape(c,0xffedb288,0,107,65,101,99,107,179,94,218,110,340,88,340,142,0,142);
        shape(c,0xff70a59b,0,110,340,110,340,142,0,142);
        shape(c,0xff347367,0,100,46,109,75,121,140,130,163,142,0,142);
        for(int i=0;i<14;i++){
            float x=(i*73)%170+75,y=113+i%6*4;
            shape(c,0xffffe5b8,x,y,x+14,y,x+4,y+1);
        }
        int ink=0xff153f3b;
        shape(c,ink,163,142,215,121,240,118,265,103,310,92,340,74,340,142);
        shape(c,0xfffff2d1,255,110,264,51,277,51,283,102);
        shape(c,0xffff7042,260,78,262,65,278,65,280,78);
        shape(c,0xffce5938,257,99,259,87,280,87,282,99);
        shape(c,0x35153f3b,270,51,277,51,283,103,272,108);
        shape(c,ink,258,52,283,52,280,57,261,57);
        shape(c,ink,260,36,270,27,281,36,278,36,278,52,263,52,263,36);
        shape(c,0xffffdd89,265,38,276,38,276,49,265,49);
        p.setColor(ink);p.setStrokeWidth(1.5f);
        c.drawLine(270,28,270,21,p);c.drawLine(270,38,270,50,p);
        for(int i=0;i<3;i++){
            int x=198+14*i,y=42-i*8+i%2*14;
            c.drawLine(x,y,x+5,y+3,p);c.drawLine(x+5,y+3,x+10,y-1,p);
        }
        for(int i=0;i<9;i++){
            int x=296+i*6,y=103-i*2;
            shape(c,ink,x-6,y,x,y-18-(i*7)%15,x+6,y);
        }
        shape(c,0xff092f2e,0,117,41,122,72,136,101,142,0,142);
        shape(c,0xff092f2e,230,142,286,115,315,114,340,100,340,142);
    }
}

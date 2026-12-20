package app.folio;

import android.content.Context;
import android.graphics.*;
import android.view.View;

class Icons extends View {
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    String type;
    Icons(Context c,String name,int color){
        super(c);type=name;p.setColor(color);p.setStrokeWidth(2);p.setStrokeCap(Paint.Cap.ROUND);
        setContentDescription(Ui.icon(name));
        setFocusable(true);
    }
    protected void onDraw(Canvas c){
        float k=Math.min(getWidth(),getHeight())/(type.equals("Play")||type.equals("Pause")?54f:40f);
        c.translate(getWidth()/2f,getHeight()/2f);c.scale(k,k);
        if(type.equals("Pause")){
            c.drawRoundRect(-8,-10,-2,10,2,2,p);c.drawRoundRect(2,-10,8,10,2,2,p);
        }else if(type.equals("Close")){
            c.drawLine(-6,-6,6,6,p);c.drawLine(-6,6,6,-6,p);
        }else if(type.equals("Add document")){
            c.drawLine(-8,0,8,0,p);c.drawLine(0,-8,0,8,p);
        }else if(type.equals("Saved audio")){
            p.setStyle(Paint.Style.STROKE);
            c.drawArc(-9,-9,9,9,180,180,false,p);
            c.drawRoundRect(-9,-1,-5,8,2,2,p);c.drawRoundRect(5,-1,9,8,2,2,p);
        }else if(type.equals("Reading tools")){
            p.setStyle(Paint.Style.STROKE);
            for(int y:new int[]{-5,5}){
                c.drawLine(-9,y,y-3,y,p);c.drawCircle(y,y,2.7f,p);c.drawLine(y+3,y,9,y,p);
            }
        }else if(type.equals("Home")){
            p.setStyle(Paint.Style.STROKE);Path roof=new Path();roof.moveTo(-10,-1);roof.lineTo(0,-10);roof.lineTo(10,-1);c.drawPath(roof,p);c.drawRoundRect(-7,-1,7,10,2,2,p);c.drawLine(-2,10,-2,3,p);c.drawLine(-2,3,2,3,p);c.drawLine(2,3,2,10,p);
        }else if(type.equals("More")){
            p.setStyle(Paint.Style.FILL);for(int x=-7;x<=7;x+=7)c.drawCircle(x,0,1.9f,p);
        }else if(type.equals("Download")){
            c.drawLine(0,-9,0,4,p);c.drawLine(-5,-1,0,4,p);c.drawLine(5,-1,0,4,p);
            c.drawLine(-7,9,7,9,p);
        }else if(type.equals("Search")){
            p.setStyle(Paint.Style.STROKE);c.drawCircle(-2,-2,6,p);c.drawLine(3,3,9,9,p);
        }else if(type.equals("Article")||type.equals("Note")){
            p.setStyle(Paint.Style.STROKE);c.drawRoundRect(-8,-10,8,10,2,2,p);
            for(int y=-5;y<=5;y+=5)c.drawLine(-4,y,4,y,p);
        }else if(type.equals("Book")){
            p.setStyle(Paint.Style.STROKE);Path page=new Path();page.moveTo(0,-7);page.quadTo(-5,-11,-11,-7);page.lineTo(-11,8);page.quadTo(-5,4,0,8);page.quadTo(5,4,11,8);page.lineTo(11,-7);page.quadTo(5,-11,0,-7);c.drawPath(page,p);c.drawLine(0,-7,0,8,p);
        }else if(type.equals("Bookmark")){
            p.setStyle(Paint.Style.STROKE);Path mark=new Path();mark.moveTo(-6,-10);mark.lineTo(6,-10);mark.lineTo(6,10);mark.lineTo(0,5);mark.lineTo(-6,10);mark.close();c.drawPath(mark,p);
        }else if(type.equals("Clock")){
            p.setStyle(Paint.Style.STROKE);c.drawCircle(0,0,10,p);c.drawLine(0,-6,0,0,p);c.drawLine(0,0,5,3,p);
        }else if(type.equals("Focus")){
            p.setStyle(Paint.Style.STROKE);for(int x:new int[]{-1,1})for(int y:new int[]{-1,1}){c.drawLine(x*10,y*10,x*5,y*10,p);c.drawLine(x*10,y*10,x*10,y*5,p);}
        }else if(type.equals("People")){
            p.setStyle(Paint.Style.STROKE);c.drawCircle(-4,-5,4,p);c.drawArc(-11,1,3,13,180,180,false,p);c.drawArc(1,-9,9,-1,-90,180,false,p);c.drawArc(4,1,13,13,180,90,false,p);
        }else if(type.equals("Sound")){
            p.setStyle(Paint.Style.STROKE);for(int x=-2;x<=2;x++){int h=10-Math.abs(x)*3;c.drawLine(x*4,-h,x*4,h,p);}
        }else if(type.equals("Draw")){
            p.setStyle(Paint.Style.STROKE);Path pen=new Path();pen.moveTo(-10,10);pen.lineTo(-7,2);pen.lineTo(6,-11);pen.lineTo(11,-6);pen.lineTo(-2,7);pen.close();c.drawPath(pen,p);c.drawLine(3,-8,8,-3,p);
        }else if(type.equals("Appearance")){
            p.setStyle(Paint.Style.STROKE);Path moon=new Path();moon.moveTo(4,-10);moon.cubicTo(-8,-12,-13,1,-6,8);moon.cubicTo(1,15,11,7,10,1);moon.cubicTo(2,5,-3,-1,4,-10);moon.close();c.drawPath(moon,p);
        }else if(type.equals("Storage")){
            p.setStyle(Paint.Style.STROKE);c.drawOval(-9,-10,9,-3,p);c.drawLine(-9,-6,-9,7,p);c.drawLine(9,-6,9,7,p);c.drawArc(-9,3,9,10,0,180,false,p);c.drawArc(-9,-3,9,4,0,180,false,p);
        }else if(type.equals("Motion")){
            p.setStyle(Paint.Style.STROKE);for(int[] a:new int[][]{{-3,-1,8},{7,-7,4}}){Path s=new Path();s.moveTo(a[0],a[1]-a[2]);s.quadTo(a[0],a[1],a[0]+a[2],a[1]);s.quadTo(a[0],a[1],a[0],a[1]+a[2]);s.quadTo(a[0],a[1],a[0]-a[2],a[1]);s.quadTo(a[0],a[1],a[0],a[1]-a[2]);c.drawPath(s,p);}
        }else if(type.equals("Backup")){
            p.setStyle(Paint.Style.STROKE);c.drawArc(-12,-5,0,7,90,180,false,p);c.drawArc(-7,-12,8,3,180,180,false,p);c.drawArc(1,-5,12,7,-90,180,false,p);c.drawLine(-6,7,-4,7,p);c.drawLine(6,7,4,7,p);c.drawLine(0,-2,0,11,p);c.drawLine(-4,7,0,11,p);c.drawLine(4,7,0,11,p);
        }else if(type.equals("Info")){
            p.setStyle(Paint.Style.STROKE);c.drawCircle(0,0,10,p);c.drawLine(0,-1,0,5,p);p.setStyle(Paint.Style.FILL);c.drawCircle(0,-5,1.4f,p);
        }else if(type.equals("Voice")){
            p.setStyle(Paint.Style.STROKE);c.drawRoundRect(-4,-10,4,3,4,4,p);c.drawArc(-8,-6,8,8,0,180,false,p);c.drawLine(0,8,0,11,p);c.drawLine(-4,11,4,11,p);
        }else if(type.equals("Translate")){
            p.setStyle(Paint.Style.STROKE);c.drawLine(-10,-7,1,-7,p);c.drawLine(-4,-10,-4,-7,p);
            c.drawLine(-7,-5,-1,1,p);c.drawLine(-1,-5,-7,1,p);
            c.drawLine(1,9,6,-3,p);c.drawLine(6,-3,11,9,p);c.drawLine(3,5,9,5,p);
        }else if(type.equals("Text")){
            p.setStyle(Paint.Style.STROKE);c.drawLine(-10,9,-3,-9,p);c.drawLine(-3,-9,4,9,p);c.drawLine(-7,2,1,2,p);
            c.drawLine(5,9,8,0,p);c.drawLine(8,0,11,9,p);
        }else if(type.equals("Library")){
            for(int x=-9;x<=2;x+=5)c.drawLine(x,-8,x,8,p);
            c.drawLine(6,-8,10,8,p);
        }else if(type.equals("Brand")){
            for(int i=-2;i<=2;i++){
                int y=11-Math.abs(i)*4;
                c.drawRoundRect(i*5-1.7f,-y,i*5+1.7f,y,2,2,p);
            }
        }else{
            if(type.startsWith("Previous"))c.scale(-1,1);
            if(!type.equals("Play")){
                c.drawLine(8,-8,8,8,p);c.translate(-2,0);c.scale(.76f,.76f);
            }
            Path path=new Path();path.moveTo(-6,-10);path.lineTo(10,0);path.lineTo(-6,10);path.close();c.drawPath(path,p);
        }
    }
}

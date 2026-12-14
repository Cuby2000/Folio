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
        }else if(type.equals("Download")){
            c.drawLine(0,-9,0,4,p);c.drawLine(-5,-1,0,4,p);c.drawLine(5,-1,0,4,p);
            c.drawLine(-7,9,7,9,p);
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

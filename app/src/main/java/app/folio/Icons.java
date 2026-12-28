package app.folio;

import android.content.Context;
import android.graphics.*;
import android.view.View;

class Icons extends View {
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    String type;
    Icons(Context c,String name,int color){
        super(c);type=name;p.setColor(color);p.setStrokeWidth(1.65f);p.setStrokeCap(Paint.Cap.ROUND);
        setContentDescription(Ui.icon(name));
        setFocusable(true);
    }
    protected void onDraw(Canvas c){draw(c,p,type,getWidth(),getHeight());}
    static android.graphics.drawable.Drawable drawable(String type,int color,int size){
        android.graphics.drawable.Drawable d=new android.graphics.drawable.Drawable(){
            final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);
            public void draw(Canvas c){c.save();c.translate(getBounds().left,getBounds().top);brush.setColor(color);Icons.draw(c,brush,type,getBounds().width(),getBounds().height());c.restore();}
            public void setAlpha(int a){brush.setAlpha(a);}
            public void setColorFilter(ColorFilter filter){brush.setColorFilter(filter);}
            public int getOpacity(){return PixelFormat.TRANSLUCENT;}
            public int getIntrinsicWidth(){return size;}
            public int getIntrinsicHeight(){return size;}
        };d.setBounds(0,0,size,size);return d;
    }
    static void draw(Canvas c,Paint p,String type,int width,int height){
        p.setStyle(Paint.Style.FILL);p.setStrokeWidth(1.65f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
        float k=Math.min(width,height)/(type.equals("Play")||type.equals("Pause")?40f:30f);
        c.translate(width/2f,height/2f);c.scale(k,k);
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
        }else if(type.equals("Right")||type.equals("Left")){
            if(type.equals("Left"))c.scale(-1,1);
            c.drawLine(-3,-6,3,0,p);c.drawLine(3,0,-3,6,p);
        }else if(type.equals("Discover")){
            p.setStyle(Paint.Style.STROKE);c.drawCircle(0,0,10,p);
            Path needle=new Path();needle.moveTo(5,-5);needle.lineTo(2,2);needle.lineTo(-5,5);needle.lineTo(-2,-2);needle.close();c.drawPath(needle,p);
        }else if(type.equals("Playlists")||type.equals("Chapters")){
            for(int y=-7;y<=7;y+=7){c.drawCircle(-9,y,1,p);c.drawLine(-4,y,y>0&&type.equals("Playlists")?1:9,y,p);}
            if(type.equals("Playlists")){c.drawCircle(6,8,3,p);c.drawLine(9,8,9,0,p);}
        }else if(type.endsWith("15 seconds")){
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.25f);
            c.save();if(type.startsWith("Back"))c.scale(-1,1);
            c.drawArc(-9,-8,9,10,-65,338,false,p);c.drawLine(0,-8,-3,-11,p);c.drawLine(0,-8,-3,-5,p);c.restore();
            p.setStyle(Paint.Style.FILL);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(8);c.drawText("15",0,4,p);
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
        }else if(type.equals("Voice")){
            p.setStyle(Paint.Style.STROKE);c.drawRoundRect(-4,-10,4,3,4,4,p);c.drawArc(-8,-6,8,8,0,180,false,p);c.drawLine(0,8,0,11,p);c.drawLine(-4,11,4,11,p);
        }else if(type.equals("Translate")){
            p.setStyle(Paint.Style.STROKE);c.drawLine(-10,-7,1,-7,p);c.drawLine(-4,-10,-4,-7,p);
            c.drawLine(-7,-5,-1,1,p);c.drawLine(-1,-5,-7,1,p);
            c.drawLine(1,9,6,-3,p);c.drawLine(6,-3,11,9,p);c.drawLine(3,5,9,5,p);
        }else if(type.equals("Text")){
            p.setStyle(Paint.Style.STROKE);c.drawLine(-10,9,-3,-9,p);c.drawLine(-3,-9,4,9,p);c.drawLine(-7,2,1,2,p);
            c.drawLine(5,9,8,0,p);c.drawLine(8,0,11,9,p);
        }else if(type.equals("Grid")){
            p.setStyle(Paint.Style.STROKE);for(int x:new int[]{-9,1})for(int y:new int[]{-9,1})c.drawRoundRect(x,y,x+8,y+8,1.7f,1.7f,p);
        }else if(type.equals("List layout")){
            for(int y:new int[]{-7,0,7}){c.drawCircle(-8,y,1.4f,p);c.drawLine(-3,y,9,y,p);}
        }else if(type.equals("Library")){
            for(int x=-9;x<=2;x+=5)c.drawLine(x,-8,x,8,p);
            c.drawLine(6,-8,10,8,p);
        }else if(type.equals("Book")){
            p.setStyle(Paint.Style.STROKE);
            Path book=new Path();book.moveTo(0,-7);book.quadTo(-6,-11,-11,-8);book.lineTo(-11,8);book.quadTo(-5,5,0,9);book.quadTo(5,5,11,8);book.lineTo(11,-8);book.quadTo(6,-11,0,-7);book.close();c.drawPath(book,p);c.drawLine(0,-7,0,9,p);
        }else if(type.equals("Person")||type.equals("Characters")){
            p.setStyle(Paint.Style.STROKE);float x=type.equals("Person")?0:-4;
            c.drawCircle(x,-5,4,p);c.drawArc(x-7,1,x+7,13,180,180,false,p);
            if(type.equals("Characters")){c.drawArc(3,-9,11,-1,-100,220,false,p);c.drawArc(2,1,14,13,265,95,false,p);}
        }else if(type.equals("Bookmark")){
            p.setStyle(Paint.Style.STROKE);Path mark=new Path();mark.moveTo(-6,-10);mark.lineTo(6,-10);mark.lineTo(6,10);mark.lineTo(0,5);mark.lineTo(-6,10);mark.close();c.drawPath(mark,p);
        }else if(type.equals("Settings")){
            p.setStyle(Paint.Style.STROKE);c.drawCircle(0,0,7,p);c.drawCircle(0,0,2.6f,p);
            for(int i=0;i<8;i++){c.save();c.rotate(i*45);c.drawLine(0,-7,0,-11,p);c.restore();}
        }else if(type.equals("Focus")){
            p.setStyle(Paint.Style.STROKE);for(int i=0;i<4;i++){c.save();c.rotate(i*90);c.drawLine(-10,-5,-10,-10,p);c.drawLine(-10,-10,-5,-10,p);c.restore();}
        }else if(type.equals("Clock")){
            p.setStyle(Paint.Style.STROKE);c.drawCircle(0,0,10,p);c.drawLine(0,-6,0,0,p);c.drawLine(0,0,5,3,p);
        }else if(type.equals("Pen")){
            p.setStyle(Paint.Style.STROKE);Path pen=new Path();pen.moveTo(-9,9);pen.lineTo(-7,2);pen.lineTo(5,-10);pen.lineTo(10,-5);pen.lineTo(-2,7);pen.close();c.drawPath(pen,p);c.drawLine(2,-7,7,-2,p);
        }else if(type.equals("Check")){
            c.drawLine(-8,0,-2,6,p);c.drawLine(-2,6,9,-6,p);
        }else if(type.equals("Stop")){
            c.drawRoundRect(-7,-7,7,7,2,2,p);
        }else if(type.equals("Brand")||type.equals("Wave")){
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

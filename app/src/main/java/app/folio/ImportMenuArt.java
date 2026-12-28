package app.folio;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Five small editorial drawings for the library import sheet, using the selected Folio palette. */
final class ImportMenuArt extends View {
    private final int kind;
    private final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);
    ImportMenuArt(Context c,int kind){super(c);this.kind=kind;setFocusable(false);setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);}
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);canvas.save();
        float size=Math.min(getWidth(),getHeight())/48f;
        canvas.translate((getWidth()-48*size)/2,(getHeight()-48*size)/2);canvas.scale(size,size);
        int ink=GlassUI.deep(),paper=Themes.mix(GlassUI.tint(),Reader.PAPER,.43f);
        brush.setStyle(Paint.Style.FILL);brush.setColor(GlassUI.tint());canvas.drawRoundRect(1,1,47,47,13,13,brush);
        brush.setStrokeWidth(1.6f);brush.setStrokeJoin(Paint.Join.ROUND);brush.setStrokeCap(Paint.Cap.ROUND);
        switch(kind){
            case 0: // open folder holding a folded document
                outline(canvas,ink,()->{Path folder=new Path();folder.moveTo(8,18);folder.lineTo(8,13);folder.quadTo(8,11,10,11);folder.lineTo(19,11);folder.lineTo(22,15);folder.lineTo(38,15);folder.lineTo(38,26);canvas.drawPath(folder,brush);});
                page(canvas,19,7,32,30,paper,ink);
                brush.setStyle(Paint.Style.FILL);brush.setColor(paper);Path front=new Path();front.moveTo(7,22);front.lineTo(41,22);front.lineTo(37,38);front.lineTo(11,38);front.close();canvas.drawPath(front,brush);
                outline(canvas,ink,()->canvas.drawPath(front,brush));
                line(canvas,ink,18,30,30,30);break;
            case 1: // clipboard + little pencil
                rect(canvas,10,11,32,38,3,paper,ink);
                rect(canvas,16,8,26,15,2,GlassUI.tint(),ink);
                line(canvas,ink,15,21,26,21);line(canvas,ink,15,26,23,26);line(canvas,ink,15,31,20,31);
                brush.setColor(paper);brush.setStyle(Paint.Style.FILL);Path pen=new Path();pen.moveTo(23,35);pen.lineTo(25,28);pen.lineTo(37,16);pen.lineTo(41,20);pen.lineTo(29,33);pen.close();canvas.drawPath(pen,brush);
                outline(canvas,ink,()->canvas.drawPath(pen,brush));line(canvas,ink,34,19,38,23);break;
            case 2: // open book with a tiny compass star
                Path book=new Path();book.moveTo(24,19);book.quadTo(16,14,8,16);book.lineTo(8,35);book.quadTo(17,33,24,38);book.quadTo(31,33,40,35);book.lineTo(40,16);book.quadTo(32,14,24,19);book.close();
                brush.setStyle(Paint.Style.FILL);brush.setColor(paper);canvas.drawPath(book,brush);outline(canvas,ink,()->canvas.drawPath(book,brush));
                line(canvas,ink,24,19,24,37);line(canvas,ink,12,23,19,24);line(canvas,ink,29,24,36,23);line(canvas,ink,12,28,19,29);line(canvas,ink,29,29,36,28);
                line(canvas,ink,24,5,24,13);line(canvas,ink,20,9,28,9);line(canvas,ink,35,7,35,12);line(canvas,ink,33,9.5f,37,9.5f);break;
            case 3: // phone with scanning brackets and download arrow
                rect(canvas,14,6,34,42,4,paper,ink);line(canvas,ink,21,10,27,10);line(canvas,ink,21,38,27,38);
                line(canvas,ink,24,16,24,29);line(canvas,ink,19,24,24,29);line(canvas,ink,29,24,24,29);
                outline(canvas,ink,()->{for(int i=0;i<4;i++){canvas.save();canvas.rotate(90*i,24,24);canvas.drawLine(7,11,7,16,brush);canvas.drawLine(7,11,11,11,brush);canvas.restore();}});break;
            default: // layered document stack
                page(canvas,16,7,38,32,paper,ink);page(canvas,11,12,33,37,paper,ink);page(canvas,6,17,28,42,paper,ink);
                line(canvas,ink,11,30,23,30);line(canvas,ink,11,35,20,35);
                brush.setStyle(Paint.Style.FILL);brush.setColor(GlassUI.tint());canvas.drawCircle(35,36,7,brush);
                outline(canvas,ink,()->canvas.drawCircle(35,36,7,brush));line(canvas,ink,31.5f,36,38.5f,36);line(canvas,ink,35,32.5f,35,39.5f);
        }
        canvas.restore();
    }
    private void outline(Canvas c,int color,Runnable draw){brush.setColor(color);brush.setStyle(Paint.Style.STROKE);draw.run();}
    private void line(Canvas c,int color,float x1,float y1,float x2,float y2){outline(c,color,()->c.drawLine(x1,y1,x2,y2,brush));}
    private void rect(Canvas c,float l,float t,float r,float b,float rad,int fill,int ink){
        brush.setStyle(Paint.Style.FILL);brush.setColor(fill);c.drawRoundRect(l,t,r,b,rad,rad,brush);
        outline(c,ink,()->c.drawRoundRect(l,t,r,b,rad,rad,brush));
    }
    private void page(Canvas c,float l,float t,float r,float b,int fill,int ink){
        Path path=new Path();path.moveTo(l,t);path.lineTo(r-6,t);path.lineTo(r,t+6);path.lineTo(r,b);path.lineTo(l,b);path.close();
        brush.setStyle(Paint.Style.FILL);brush.setColor(fill);c.drawPath(path,brush);outline(c,ink,()->c.drawPath(path,brush));
        line(c,ink,r-6,t,r-6,t+6);line(c,ink,r-6,t+6,r,t+6);
    }
}

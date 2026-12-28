package app.folio;
final class ReadingGesture {
    static final int NONE=0,TAP=1,NEXT=2,PREVIOUS=3;
    static int classify(float dx,float dy,long ms,boolean atTop,boolean atBottom){
        float x=Math.abs(dx),y=Math.abs(dy);
        if(ms<=300&&x<10&&y<10)return TAP;
        if(ms<=1000&&x>=65&&x>y*1.65f)return dx<0?NEXT:PREVIOUS;
        if(ms<=900&&y>=85&&y>x*1.65f){
            if(atBottom&&dy<0)return NEXT;
            if(atTop&&dy>0)return PREVIOUS;
        }
        return NONE;
    }
}
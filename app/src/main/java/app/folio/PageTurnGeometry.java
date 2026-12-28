package app.folio;
/** Pure geometry shared by the finger-controlled and automatic landscape page turn. */
final class PageTurnGeometry {
    static float clamp(float f){return Math.max(0,Math.min(1,f));}
    static float drag(int direction,float down,float x,float width,boolean spread){
        return clamp(direction*(down-x)/Math.max(1,width*(spread?.5f:1f)));
    }
    static float phase(float f){return (float)Math.sin(Math.PI*clamp(f));}
    static float extent(float width,float f){return Math.abs((float)Math.cos(Math.PI*clamp(f)))*width*.5f;}
    static float x(float width,float f,boolean right,float u){
        float t=right?u:1-u;
        float bend=(float)Math.sin(Math.PI*t)*.15f*phase(f);
        return width*.5f+(right?1:-1)*extent(width,f)*(t+bend);
    }
    static float y(float height,float f,boolean right,float u,float v){
        float t=right?u:1-u;
        float lift=height*.065f*phase(f)*t*t;
        return lift+v*(height-2*lift);
    }
}

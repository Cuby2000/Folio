package app.folio;
public final class PageTurnGeometryTest {
    static void eq(float a,float b){if(Math.abs(a-b)>.001f)throw new AssertionError(a+" != "+b);}
    public static void main(String[] args){
        eq(PageTurnGeometry.drag(1,900,400,1000,true),1);
        eq(PageTurnGeometry.drag(-1,100,350,1000,true),.5f);
        eq(PageTurnGeometry.drag(1,900,400,1000,false),.5f);
        eq(PageTurnGeometry.drag(1,100,500,1000,true),0);
        for(int i=0;i<=100;i++){
            float f=i/100f;
            eq(PageTurnGeometry.x(1000,f,true,0),500);
            eq(PageTurnGeometry.x(1000,f,false,1),500);
            eq(PageTurnGeometry.y(600,f,true,0,0),0);
            eq(PageTurnGeometry.y(600,f,false,1,1),600);
            for(int j=0;j<24;j++){
                float u=j/24f,v=(j+1)/24f;
                if(PageTurnGeometry.x(1000,f,true,u)>PageTurnGeometry.x(1000,f,true,v))throw new AssertionError("folded mesh");
            }
        }
        eq(PageTurnGeometry.x(1000,0,true,1),1000);
        eq(PageTurnGeometry.x(1000,1,false,0),0);
        eq(PageTurnGeometry.extent(1000,.5f),0);
        System.out.println("Page turn geometry passed");
    }
}

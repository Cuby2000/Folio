package app.folio;
public class ReadingGestureTest{
    static void eq(int a,int b){if(a!=b)throw new AssertionError(a+" != "+b);}
    public static void main(String[] args){
        eq(ReadingGesture.classify(2,-3,120,false,false),ReadingGesture.TAP);
        eq(ReadingGesture.classify(1,1,800,false,false),ReadingGesture.NONE);
        eq(ReadingGesture.classify(-100,12,350,false,false),ReadingGesture.NEXT);
        eq(ReadingGesture.classify(100,12,350,false,false),ReadingGesture.PREVIOUS);
        eq(ReadingGesture.classify(2,-150,300,false,false),ReadingGesture.NONE);
        eq(ReadingGesture.classify(2,-150,300,false,true),ReadingGesture.NEXT);
        eq(ReadingGesture.classify(2,150,300,true,false),ReadingGesture.PREVIOUS);
        eq(ReadingGesture.classify(-80,-90,300,false,true),ReadingGesture.NONE);
        System.out.println("Reading gesture checks passed");
    }
}
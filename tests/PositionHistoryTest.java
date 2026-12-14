package app.folio;
import java.util.*;
public class PositionHistoryTest {
    static void eq(Object a,Object b){if(!a.equals(b))throw new AssertionError(a+" != "+b);}
    public static void main(String[] args){
        String a=PositionHistory.push(PositionHistory.decode("",500),42);
        String b=PositionHistory.push(PositionHistory.decode(a,500),170);
        eq(PositionHistory.decode(b,500),Arrays.asList(170,42));
        eq(PositionHistory.remove(PositionHistory.decode(b,500),170),"42");
        eq(PositionHistory.push(PositionHistory.decode(b,500),42),"42,170");
        eq(PositionHistory.decode("a,42,-1,600,42,0",500),Arrays.asList(42,0));
        List<Integer> many=new ArrayList<>();for(int i=0;i<100;i++)many.add(i);
        eq(PositionHistory.decode(PositionHistory.push(many,300),500).size(),30);
        System.out.println("Reading position history checks passed");
    }
}
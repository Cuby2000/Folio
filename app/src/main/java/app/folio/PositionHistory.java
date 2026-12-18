package app.folio;
import java.util.*;
final class PositionHistory {
    static final int LIMIT=30;
    static List<Integer> decode(String raw,int size){
        ArrayList<Integer> result=new ArrayList<>();
        if(raw==null||raw.length()>1000||size<=0)return result;
        for(String token:raw.split(",")){
            try{int v=Integer.parseInt(token);if(v>=0&&v<size&&!result.contains(v))result.add(v);if(result.size()==LIMIT)break;}catch(NumberFormatException ignored){}
        }
        return result;
    }
    static String encode(List<Integer> values){
        StringBuilder out=new StringBuilder();
        for(int i=0;i<Math.min(LIMIT,values.size());i++){if(i>0)out.append(',');out.append(values.get(i));}
        return out.toString();
    }
    static String push(List<Integer> old,int origin){
        ArrayList<Integer> next=new ArrayList<>(old);next.remove(Integer.valueOf(origin));next.add(0,origin);return encode(next);
    }
    static String remove(List<Integer> old,int at){
        ArrayList<Integer> next=new ArrayList<>(old);next.remove(Integer.valueOf(at));return encode(next);
    }
}
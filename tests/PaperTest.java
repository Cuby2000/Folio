package app.folio;
import java.util.*;
public final class PaperTest {
    static void require(boolean v,String message){if(!v)throw new AssertionError(message);}
    static double luminance(int color){
        double sum=0;int[] shifts={16,8,0};double[] weights={.2126,.7152,.0722};
        for(int i=0;i<3;i++){double s=((color>>shifts[i])&255)/255.0;sum+=weights[i]*(s<=.04045?s/12.92:Math.pow((s+.055)/1.055,2.4));}return sum;
    }
    public static void main(String[] args){
        require(PaperPatterns.NAMES.length==12,"twelve styles");
        Set<Integer> distinct=new HashSet<>();
        for(int i=0;i<PaperPatterns.NAMES.length;i++){
            int[] plain=PaperPatterns.pixels(i,0),low=PaperPatterns.pixels(i,1),medium=PaperPatterns.pixels(i,2);
            require(plain.length==65536,"tile size");require(Arrays.stream(plain).allMatch(x->x==plain[0]),"off means flat");
            require(Arrays.equals(medium,PaperPatterns.pixels(i,2)),"deterministic tile");
            if(i!=0){require(!Arrays.equals(plain,low),"visible grain");require(!Arrays.equals(low,medium),"strength differs");}
            require(distinct.add(Arrays.hashCode(medium)),"unique style");
            double foreground=luminance(PaperPatterns.dark(i)?0xffe6eee9:0xff333b49);
            for(int color:medium){double bg=luminance(color),ratio=(Math.max(bg,foreground)+.05)/(Math.min(bg,foreground)+.05);require(ratio>=4.5,"text contrast "+i);}
        }
        System.out.println("PaperTest passed: 12 styles, distinct patterns, deterministic rendering, texture off, contrast.");
    }
}

package app.folio;

import java.io.*;
import java.util.*;

/** Prefix sums of decoded audio. Missing sentences contribute no saved time. */
final class AudioTimeline {
    final long[] millis;
    final int count;
    final File dir;
    final int[] order;
    AudioTimeline(Recording rec,int[] order,AudioTimeline previous)throws IOException{
        this.order=order;dir=rec.dir;
        int size=order==null?rec.total:order.length;
        millis=new long[size+1];
        int rate=rec.hz==0?new Recording(dir).hz:rec.hz;
        BitSet saved=new BitSet();
        for(int index:rec.indices())if(index>=0&&index<rec.total)saved.set(index);
        int found=0;
        for(int i=0;i<size;i++){
            int index=order==null?i:order[i];
            long length=0;
            if(saved.get(index)){
                if(previous!=null&&previous.dir.equals(dir)&&previous.order==order)
                    length=previous.millis[i+1]-previous.millis[i];
                if(length==0)length=rec.pcmBytes(index)*500/rate;
                if(length>0)found++;
            }
            millis[i+1]=millis[i]+length;
        }
        count=found;
    }
    long total(){return millis[millis.length-1];}
    int locate(long time){
        int low=0,high=millis.length-1;
        while(low+1<high){
            int mid=(low+high)>>>1;
            if(millis[mid]<=time)low=mid;else high=mid;
        }
        return low;
    }
    static String clock(long ms){
        long s=Math.max(0,ms)/1000;
        return String.format(Locale.ROOT,"%d:%02d:%02d",s/3600,s/60%60,s%60);
    }
}

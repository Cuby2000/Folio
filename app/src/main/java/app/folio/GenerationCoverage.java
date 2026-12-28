package app.folio;

/** A compact, book-ordered map of actual saved sentences, not a simulated waveform. */
final class GenerationCoverage {
    final long[] millis;
    final int[] missing;
    final float[] blocks;
    GenerationCoverage(long[] millis,int bins){
        this.millis=millis;
        int total=Math.max(0,millis.length-1);
        missing=new int[total+1];missing[total]=total;
        for(int i=total-1;i>=0;i--)missing[i]=millis[i+1]>millis[i]?missing[i+1]:i;
        blocks=new float[Math.max(1,Math.min(bins,total))];
        for(int b=0;b<blocks.length;b++){
            int from=(int)((long)b*total/blocks.length),to=(int)((long)(b+1)*total/blocks.length),count=0;
            for(int i=from;i<to;i++)if(millis[i+1]>millis[i])count++;
            blocks[b]=count/(float)Math.max(1,to-from);
        }
    }
    long readyFrom(int pos,long offset){
        if(pos<0||pos>=missing.length-1)return 0;
        return Math.max(0,millis[missing[pos]]-millis[pos]-Math.max(0,offset));
    }
}

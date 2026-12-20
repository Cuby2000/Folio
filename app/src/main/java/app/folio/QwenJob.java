package app.folio;

import java.util.List;

/** Independent disk-backed render job; sentence indices and audio are identical to live reading. */
final class QwenJob {
    final Recording recording;
    final List<List<Cast.Part>> parts;
    final int from;
    final boolean[] counted;
    final long[] lengths;
    volatile boolean canceled;
    volatile int completed;
    volatile int processing=-1;
    volatile long bytes,storedBytes;
    final RemainingTime eta=new RemainingTime();
    volatile int remainingWork=-1;
    String estimate(){return canceled?"Stopping…":remainingWork==0?"Finishing…":eta.label(remainingWork<0?recording.total-completed:remainingWork);}
    QwenJob(Recording recording,List<List<Cast.Part>> parts,int from){
        this.recording=recording;this.parts=parts;
        this.from=Math.max(0,Math.min(recording.total-1,from));
        counted=new boolean[recording.total];lengths=new long[recording.total];
    }
    static int index(int from,int offset,int total){return (from+offset)%total;}
    void scan(){for(int i:recording.indices())if(i>=0&&i<recording.total)mark(i);}
    void mark(int index){
        long length;try{length=recording.pcmBytes(index);}catch(java.io.IOException e){return;}
        synchronized(this){if(length>0&&!counted[index]){counted[index]=true;lengths[index]=length;completed++;bytes+=length;}}
    }
    synchronized GenerationCoverage coverage(int bins){
        long[] prefix=new long[lengths.length+1];int rate=recording.hz>0?recording.hz:24000;
        for(int i=0;i<lengths.length;i++)prefix[i+1]=prefix[i]+lengths[i]*500/rate;
        return new GenerationCoverage(prefix,bins);
    }
    static String duration(long bytes){
        long seconds=bytes/48000;
        return seconds>=3600?String.format(java.util.Locale.ROOT,"%dh %02dm",seconds/3600,seconds/60%60):String.format(java.util.Locale.ROOT,"%dm %02ds",seconds/60,seconds%60);
    }
}

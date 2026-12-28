package app.folio;

import java.util.List;

/** Independent disk-backed render job; sentence indices and audio are identical to live reading. */
final class QwenJob {
    final Recording recording;
    final List<List<Cast.Part>> parts;
    final int from;
    final int speaker;
    boolean phone(){return parts==null&&speaker<0;}
    final boolean[] counted;
    final long[] lengths,storageLengths;
    volatile boolean canceled;
    volatile int completed;
    volatile int processing=-1;
    volatile long bytes,storedBytes;
    final RemainingTime eta=new RemainingTime();
    volatile int remainingWork=-1;
    String estimate(){return canceled?"Stopping…":remainingWork==0?"Finishing…":eta.label(remainingWork<0?recording.total-completed:remainingWork);}
    QwenJob(Recording recording,List<List<Cast.Part>> parts,int from){
        this(recording,parts,from,0);
    }
    QwenJob(Recording recording,List<List<Cast.Part>> parts,int from,int speaker){
        this.recording=recording;this.parts=parts;this.speaker=speaker;
        this.from=Math.max(0,Math.min(recording.total-1,from));
        counted=new boolean[recording.total];lengths=new long[recording.total];storageLengths=new long[recording.total];
    }
    static int index(int from,int offset,int total){return (from+offset)%total;}
    void scan(){if(recording.hz==0)try{recording.hz=new Recording(recording.dir).hz;}catch(java.io.IOException ignored){}for(int i:recording.indices())if(i>=0&&i<recording.total)mark(i);}
    void mark(int index){
        long length;try{length=recording.pcmBytes(index);}catch(java.io.IOException e){return;}
        long stored=length>0?recording.part(index).length():0;
        synchronized(this){
            if(length>0&&!counted[index]){counted[index]=true;completed++;}
            if(length==0&&counted[index]){counted[index]=false;completed--;}
            bytes+=length-lengths[index];lengths[index]=length;
            storedBytes+=stored-storageLengths[index];storageLengths[index]=stored;
        }
    }
    synchronized GenerationCoverage coverage(int bins){
        long[] prefix=new long[lengths.length+1];int rate=recording.hz>0?recording.hz:24000;
        for(int i=0;i<lengths.length;i++)prefix[i+1]=prefix[i]+lengths[i]*500/rate;
        return new GenerationCoverage(prefix,bins);
    }
    static String duration(long bytes){
        return duration(bytes,24000);
    }
    static String duration(long bytes,int rate){
        long seconds=bytes/(2L*Math.max(1,rate));
        return seconds>=3600?String.format(java.util.Locale.ROOT,"%dh %02dm",seconds/3600,seconds/60%60):String.format(java.util.Locale.ROOT,"%dm %02ds",seconds/60,seconds%60);
    }
}

package app.folio;
import java.util.Locale;

/** Estimates from observed work only; uses a monotonic clock and ignores cached work. */
final class RemainingTime {
    private double average;
    private int samples;
    private long lastTime=-1,lastUnits;
    synchronized void sample(long durationMs,long units){
        if(durationMs<=0||units<=0)return;
        double rate=(double)durationMs/units;
        average=samples==0?rate:average*.75+rate*.25;
        samples++;
    }
    synchronized void progress(long now,long done){
        if(lastTime<0||done<lastUnits){lastTime=now;lastUnits=done;return;}
        if(done>lastUnits){sample(now-lastTime,done-lastUnits);lastTime=now;lastUnits=done;}
    }
    synchronized long remaining(long units){return samples==0?-1:Math.max(0,(long)(average*Math.max(0,units)));}
    synchronized String label(long units){return format(remaining(units));}
    static String format(long ms){
        if(ms<0)return "Estimating time…";
        if(ms<60000)return "About "+Math.max(1,(ms+4999)/5000*5)+" sec left";
        long minutes=(ms+30000)/60000;
        if(minutes<60)return "About "+minutes+" min left";
        return String.format(Locale.ROOT,"About %dh %02dm left",minutes/60,minutes%60);
    }
}

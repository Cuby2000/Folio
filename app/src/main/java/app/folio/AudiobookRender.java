package app.folio;

import android.os.SystemClock;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** One service-owned silent render. Completed sentence files are also the resume checkpoint. */
final class AudiobookRender {
    final Narrator n;
    final Recording recording;
    final List<String> lines;
    final List<List<Cast.Part>> cast;
    final int speaker;
    final boolean previous;
    volatile boolean canceled;
    AudiobookRender(Narrator n){
        this.n=n;recording=n.edition();lines=n.lines;
        cast=n.castEnabled()?n.castPlan():null;speaker=n.speaker;previous=false;
    }
    AudiobookRender(Narrator n,Recording rec,List<List<Cast.Part>> cast,boolean previous){this.n=n;recording=rec;lines=rec.source;this.cast=cast;speaker=0;this.previous=previous;}
    void cancel(){
        canceled=true;
        if(cast==null&&speaker<0){
            PhoneAudio pending=n.capture;
            if(n.engine!=null)n.engine.stop();
            if(pending!=null)pending.done.countDown();
        }
    }
    String label(int ready,int made,long elapsed){
        String label=ready+" / "+lines.size()+" sentences ready";
        if(made>=3&&ready<lines.size()){
            long seconds=Math.max(1,Math.round((elapsed/1000.0/made)*(lines.size()-ready)));
            label+=" · about "+(seconds>=3600?String.format(Locale.ROOT,"%dh %02dm",seconds/3600,seconds/60%60):seconds>=60?((seconds+59)/60)+" min":seconds+" sec")+" left";
        }
        return label;
    }
    void progress(int ready,int made,long elapsed){
        String status=label(ready,made,elapsed);
        int percent=(int)(100L*ready/Math.max(1,lines.size()));
        n.main.post(()->{if(n.audiobook==this&&!canceled)n.jobProgress(status,percent);});
    }
    void run(){
        String outcome;
        try{
            int ready=0,made=0;
            for(int i=0;i<lines.size();i++)if(recording.part(i).isFile()&&recording.part(i).length()>0)ready++;
            progress(ready,0,0);
            final int initiallyReady=ready;
            long start=SystemClock.elapsedRealtime(),last=0;
            for(int i=0;i<lines.size()&&!canceled;i++){
                File part=recording.part(i);
                if(part.isFile()&&part.length()>0){recording.compressExisting(i);continue;}
                if(part.exists()&&!part.delete())throw new IOException("Invalid audio file");
                if(cast!=null)n.neural.generateCast(recording,i,cast.get(i),recording.speed,previous).get();
                else if(speaker>=0)n.neural.generate(recording,i,lines,speaker,recording.speed).get();
                else phone(i,lines.get(i));
                if(canceled)break;
                if(!part.isFile()||part.length()==0)throw new IOException("Audio was not saved");
                // Breath-group synthesis may save the following sentence as well. Recount
                // periodically for an accurate progress number without scanning on every update.
                made++;long now=SystemClock.elapsedRealtime();
                if(now-last>=750||i==lines.size()-1){
                    ready=0;for(int j=0;j<lines.size();j++)if(recording.part(j).isFile()&&recording.part(j).length()>0)ready++;
                    progress(ready,Math.max(0,ready-initiallyReady),now-start);last=now;
                }
            }
            if(!canceled)progress(lines.size(),Math.max(0,lines.size()-initiallyReady),SystemClock.elapsedRealtime()-start);
            outcome=canceled?"Audiobook paused · saved audio is kept. Tap Generate audiobook to resume.":"Audiobook saved · ready to listen offline.";
        }catch(Exception|LinkageError ex){
            outcome=canceled?"Audiobook paused · saved audio is kept.":"Generation stopped · saved audio is kept. Check storage or voice and retry.";
            android.util.Log.w("Folio","Audiobook render stopped",ex);
        }
        final String message=outcome;
        n.main.post(()->{if(n.audiobook==this){n.audiobook=null;n.endJob(message);}});
    }
    void phone(int index,String text)throws Exception{
        File temp=File.createTempFile("render",".wav",n.getCacheDir());
        PhoneAudio audio=new PhoneAudio("make"+System.nanoTime(),recording,index);
        try{
            n.capture=audio;n.engine.setSpeechRate(recording.speed);
            if(canceled||n.engine.synthesizeToFile(text,null,temp,audio.token)!=0||!audio.done.await(120,TimeUnit.SECONDS)||canceled)throw new IOException("Phone synthesis interrupted");
            recording.save(index,audio.clip(),audio.ticket);
        }finally{n.capture=null;temp.delete();}
    }
}

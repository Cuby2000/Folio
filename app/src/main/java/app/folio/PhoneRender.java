package app.folio;

import android.content.Context;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.speech.tts.UtteranceProgressListener;
import java.io.*;
import java.util.Set;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;

/** Separate offline device-TTS session. Never steals the live reader's capture or engine. */
final class PhoneRender implements AutoCloseable {
    private final Context context;
    private TextToSpeech engine;
    private volatile PhoneAudio active;
    PhoneRender(Context c){context=c.getApplicationContext();}
    void prepare(String packageName,String voiceName,BooleanSupplier canceled)throws Exception{
        CountDownLatch ready=new CountDownLatch(1);int[] result={TextToSpeech.ERROR};
        engine=new TextToSpeech(context,status->{result[0]=status;ready.countDown();},packageName);
        waitFor(ready,30,canceled);
        if(result[0]!=TextToSpeech.SUCCESS)throw new IOException("Device voice engine is unavailable");
        Set<Voice> voices=engine.getVoices();
        Voice selected=null;
        if(voices!=null)for(Voice v:voices)if(v.getName().equals(voiceName)&&!v.isNetworkConnectionRequired()&&(v.getFeatures()==null||!v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))){selected=v;break;}
        if(selected==null||engine.setVoice(selected)!=TextToSpeech.SUCCESS)throw new IOException("The selected offline device voice is unavailable");
        engine.setOnUtteranceProgressListener(new UtteranceProgressListener(){
            public void onStart(String token){}
            public void onBeginSynthesis(String token,int hz,int format,int channels){PhoneAudio a=active;if(a!=null&&a.token.equals(token))a.begin(hz,format,channels);}
            public void onAudioAvailable(String token,byte[] bytes){PhoneAudio a=active;if(a!=null&&a.token.equals(token))a.chunk(bytes);}
            public void onRangeStart(String token,int start,int end,int frame){PhoneAudio a=active;if(a!=null&&a.token.equals(token))a.range(start,end,frame);}
            public void onDone(String token){complete(token,true);}
            public void onError(String token){complete(token,false);}
            public void onStop(String token,boolean interrupted){complete(token,false);}
            private void complete(String token,boolean success){PhoneAudio a=active;if(a!=null&&a.token.equals(token)){a.success=success;a.done.countDown();}}
        });
    }
    private static void waitFor(CountDownLatch latch,int seconds,BooleanSupplier canceled)throws Exception{
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(seconds);
        while(!canceled.getAsBoolean()){if(latch.await(250,TimeUnit.MILLISECONDS))return;if(System.nanoTime()>=deadline)throw new IOException("Device voice timed out");}
        throw new CancellationException();
    }
    private Recording.Clip synthesize(Recording rec,int index,String text,float speed,int style,BooleanSupplier canceled)throws Exception{
        File temp=File.createTempFile("folio-phone-",".wav",context.getCacheDir());
        PhoneAudio audio=new PhoneAudio("render"+System.nanoTime(),rec,index);
        try{
            active=audio;engine.setSpeechRate(VoiceStyle.pace(text,"",speed,style));
            if(canceled.getAsBoolean()||engine.synthesizeToFile(text,null,temp,audio.token)!=TextToSpeech.SUCCESS)throw new IOException("Device synthesis could not start");
            waitFor(audio.done,120,canceled);
            if(canceled.getAsBoolean())throw new CancellationException();
            Recording.Clip clip;
            try{clip=audio.clip();}catch(IOException e){
                if(!audio.success)throw e;
                clip=PhoneWave.read(temp);clip.words=audio.timings(clip.pcm.length);
            }
            if(style==0)return clip;
            Recording.Clip styled=new Recording.Clip(VoiceStyle.pcm(clip.pcm,clip.rate,text,"",style),clip.rate);
            styled.words=clip.words;return styled;
        }finally{active=null;temp.delete();}
    }
    void generate(Recording rec,int index,String text,BooleanSupplier canceled)throws Exception{
        long ticket=Recording.epoch;
        Recording.Clip clip=synthesize(rec,index,text,rec.speed,VoiceStyle.fromRecording(rec.voice),canceled);
        if(rec.bibleAudio())clip=Recording.bibleRate(clip);
        if(!canceled.getAsBoolean()){rec.save(index,clip,ticket);rec.saveWords(index,clip.words,ticket);}
    }
    Recording.Clip preview(String text,float speed,int style,BooleanSupplier canceled)throws Exception{
        return synthesize(null,-1,text,speed,style,canceled);
    }
    @Override public void close(){if(engine!=null){try{engine.stop();engine.shutdown();}catch(RuntimeException ignored){}engine=null;}}
}

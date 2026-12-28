package app.folio;

import android.media.AudioFormat;
import java.io.*;
import java.nio.*;
import java.util.concurrent.CountDownLatch;
import java.util.*;

/** A single Android TTS synthesis. Preview tokens are never captured. */
final class PhoneAudio {
    final String token;
    final Recording recording;
    final int index;
    final long ticket=Recording.epoch;
    final CountDownLatch done=new CountDownLatch(1);
    final ByteArrayOutputStream raw=new ByteArrayOutputStream();
    int rate,format,channels;
    private final List<int[]> ranges=new ArrayList<>();
    volatile boolean success;
    PhoneAudio(String token,Recording rec,int index){this.token=token;recording=rec;this.index=index;}
    synchronized void begin(int rate,int format,int channels){
        this.rate=rate;this.format=format;this.channels=channels;
    }
    synchronized void chunk(byte[] bytes){
        if(raw.size()<16000000)raw.write(bytes,0,bytes.length);
    }
    synchronized void range(int start,int end,int frame){
        if(start>=0&&end>start&&frame>=0&&ranges.size()<10000)ranges.add(new int[]{start,end,frame});
    }
    synchronized WordTiming[] timings(int frames){
        ArrayList<WordTiming> result=new ArrayList<>();
        for(int i=0;i<ranges.size();i++){
            int[] range=ranges.get(i);
            int end=i+1<ranges.size()?Math.min(frames,ranges.get(i+1)[2]):frames;
            if(range[2]>=end||(!result.isEmpty()&&range[2]<result.get(result.size()-1).until))continue;
            result.add(new WordTiming(range[0],range[1],range[2],end));
        }
        return result.toArray(new WordTiming[0]);
    }
    synchronized Recording.Clip clip()throws IOException{
        if(!success || channels<1 || rate<4000 || raw.size()==0 || raw.size()>=16000000)
            throw new IOException("Phone voice did not return audio");
        int width=format==AudioFormat.ENCODING_PCM_16BIT?2:format==AudioFormat.ENCODING_PCM_8BIT?1:
            format==AudioFormat.ENCODING_PCM_FLOAT?4:0;
        if(width==0)throw new IOException("Unsupported audio");
        ByteBuffer b=ByteBuffer.wrap(raw.toByteArray()).order(ByteOrder.LITTLE_ENDIAN);
        short[] samples=new short[b.remaining()/width/channels];
        for(int i=0;i<samples.length;i++){
            int sum=0;
            for(int c=0;c<channels;c++){
                sum+=width==2?b.getShort():width==1?((b.get()&255)-128)*256:
                    (int)(Math.min(1,Math.max(-1,b.getFloat()))*32767);
            }
            samples[i]=(short)(sum/channels);
        }
        Recording.Clip result=new Recording.Clip(samples,rate);result.words=timings(samples.length);return result;
    }
}

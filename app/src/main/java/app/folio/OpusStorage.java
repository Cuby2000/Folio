package app.folio;

import android.media.*;
import android.os.Build;
import android.os.SystemClock;
import java.io.*;
import java.nio.*;
import java.util.Arrays;

/** Android 10+ platform Opus. The original sample count is retained outside the Ogg stream. */
final class OpusStorage implements Recording.Compressor {
    static final int BITRATE=40000;
    static void install(){if(Build.VERSION.SDK_INT>=29)Recording.compressor=new OpusStorage();}
    private static short[] resample(short[] source,int from,int to,int count){
        if(from==to&&source.length==count)return source;
        short[] out=new short[count];
        if(source.length==0)return out;
        for(int i=0;i<count;i++){
            double at=i*(double)from/to;
            int j=Math.min(source.length-1,(int)at),k=Math.min(j+1,source.length-1);
            double f=Math.max(0,Math.min(1,at-j));
            out[i]=(short)Math.round(source[j]*(1-f)+source[k]*f);
        }
        return out;
    }
    public void encode(File file,Recording.Clip clip)throws IOException{
        MediaCodec codec=null;MediaMuxer mux=null;boolean muxStarted=false,codecStarted=false;
        try{
            final int rate=48000;
            short[] pcm=resample(clip.pcm,clip.rate,rate,(int)Math.max(1,Math.round(clip.pcm.length*(double)rate/clip.rate)));
            MediaFormat f=MediaFormat.createAudioFormat("audio/opus",rate,1);
            f.setInteger(MediaFormat.KEY_BIT_RATE,BITRATE);
            f.setInteger(MediaFormat.KEY_PCM_ENCODING,AudioFormat.ENCODING_PCM_16BIT);
            f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE,16384);
            codec=MediaCodec.createEncoderByType("audio/opus");codec.configure(f,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);codec.start();codecStarted=true;
            mux=new MediaMuxer(file.getAbsolutePath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG);
            int at=0,track=-1;boolean inputDone=false,outputDone=false;
            MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();long deadline=SystemClock.elapsedRealtime()+60000;
            while(!outputDone){
                if(Thread.currentThread().isInterrupted()||SystemClock.elapsedRealtime()>deadline)throw new IOException("Opus encoder timeout");
                if(!inputDone){
                    int id=codec.dequeueInputBuffer(10000);
                    if(id>=0){
                        ByteBuffer b=codec.getInputBuffer(id);b.clear();b.order(ByteOrder.LITTLE_ENDIAN);
                        int count=Math.min(pcm.length-at,b.remaining()/2);
                        for(int i=0;i<count;i++)b.putShort(pcm[at+i]);
                        boolean eos=count==0;
                        codec.queueInputBuffer(id,0,count*2,at*1000000L/rate,eos?MediaCodec.BUFFER_FLAG_END_OF_STREAM:0);
                        at+=count;inputDone=eos;
                    }
                }
                int id=codec.dequeueOutputBuffer(info,10000);
                if(id==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
                    track=mux.addTrack(codec.getOutputFormat());mux.start();muxStarted=true;
                }else if(id>=0){
                    ByteBuffer b=codec.getOutputBuffer(id);
                    if(info.size>0&&(info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0){
                        if(!muxStarted)throw new IOException("Missing Opus format");
                        b.position(info.offset);b.limit(info.offset+info.size);mux.writeSampleData(track,b,info);
                    }
                    outputDone=(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;
                    codec.releaseOutputBuffer(id,false);
                }
            }
            if(!muxStarted)throw new IOException("No Opus audio");
            mux.stop();muxStarted=false;mux.release();mux=null;
            if(file.length()<64)throw new IOException("Empty Opus file");
        }catch(Exception e){throw new IOException("Opus encoding failed",e);}
        finally{
            if(codec!=null){try{if(codecStarted)codec.stop();}catch(Exception ignored){}try{codec.release();}catch(Exception ignored){}}
            if(mux!=null){try{if(muxStarted)mux.stop();}catch(Exception ignored){}try{mux.release();}catch(Exception ignored){}}
        }
    }
    public Recording.Clip decode(File file,int originalRate,int samples)throws IOException{
        if(samples<=0||samples>16000000)throw new IOException("Invalid saved sample count");
        MediaExtractor ex=new MediaExtractor();MediaCodec codec=null;boolean started=false;
        try{
            ex.setDataSource(file.getAbsolutePath());int track=-1;MediaFormat f=null;
            for(int i=0;i<ex.getTrackCount();i++){MediaFormat candidate=ex.getTrackFormat(i);if("audio/opus".equals(candidate.getString(MediaFormat.KEY_MIME))){track=i;f=candidate;break;}}
            if(track<0)throw new IOException("Opus track missing");
            ex.selectTrack(track);codec=MediaCodec.createDecoderByType("audio/opus");codec.configure(f,null,null,0);codec.start();started=true;
            ByteArrayOutputStream out=new ByteArrayOutputStream();MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
            boolean inputDone=false,outputDone=false;int rate=f.getInteger(MediaFormat.KEY_SAMPLE_RATE);long deadline=SystemClock.elapsedRealtime()+60000;
            while(!outputDone){
                if(Thread.currentThread().isInterrupted()||SystemClock.elapsedRealtime()>deadline)throw new IOException("Opus decoder timeout");
                if(!inputDone){
                    int id=codec.dequeueInputBuffer(10000);
                    if(id>=0){ByteBuffer b=codec.getInputBuffer(id);b.clear();int count=ex.readSampleData(b,0);
                        if(count<0){codec.queueInputBuffer(id,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);inputDone=true;}
                        else{codec.queueInputBuffer(id,0,count,ex.getSampleTime(),0);ex.advance();}
                    }
                }
                int id=codec.dequeueOutputBuffer(info,10000);
                if(id==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
                    MediaFormat actual=codec.getOutputFormat();rate=actual.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    if(actual.getInteger(MediaFormat.KEY_CHANNEL_COUNT)!=1||(actual.containsKey(MediaFormat.KEY_PCM_ENCODING)&&actual.getInteger(MediaFormat.KEY_PCM_ENCODING)!=AudioFormat.ENCODING_PCM_16BIT))throw new IOException("Unexpected decoded format");
                }else if(id>=0){
                    ByteBuffer b=codec.getOutputBuffer(id);
                    if(info.size>0&&(info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0){byte[] bytes=new byte[info.size];b.position(info.offset);b.limit(info.offset+info.size);b.get(bytes);out.write(bytes);if(out.size()>64000000)throw new IOException("Decoded audio too large");}
                    outputDone=(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;codec.releaseOutputBuffer(id,false);
                }
            }
            byte[] raw=out.toByteArray();if(raw.length==0||raw.length%2!=0)throw new IOException("Empty Opus audio");
            short[] pcm=new short[raw.length/2];ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(pcm);
            // Container/codec delay may add padding; do not stretch the original timeline.
            int expected=(int)Math.round(samples*(double)rate/originalRate);
            if(Math.abs(pcm.length-expected)>rate/4)throw new IOException("Unexpected Opus duration");
            pcm=Arrays.copyOf(pcm,expected);
            return new Recording.Clip(resample(pcm,rate,originalRate,samples),originalRate);
        }catch(Exception e){throw new IOException("Opus decoding failed",e);}
        finally{ex.release();if(codec!=null){try{if(started)codec.stop();}catch(Exception ignored){}try{codec.release();}catch(Exception ignored){}}}
    }
}

package app.folio;
import android.media.*;
import java.io.*;
import java.nio.*;
import java.util.function.BooleanSupplier;

/** Decode short genuine model comparison clips for the same local DSP as live synthesis. */
final class SampleDecode {
    static Recording.Clip read(File file,BooleanSupplier cancelled)throws IOException{
        MediaExtractor extractor=new MediaExtractor();MediaCodec codec=null;
        try{
            extractor.setDataSource(file.getAbsolutePath());
            MediaFormat format=null;
            for(int t=0;t<extractor.getTrackCount();t++){
                MediaFormat f=extractor.getTrackFormat(t);String mime=f.getString(MediaFormat.KEY_MIME);
                if(mime!=null&&mime.startsWith("audio/")){format=f;extractor.selectTrack(t);break;}
            }
            if(format==null)throw new IOException("No audio track");
            codec=MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME));codec.configure(format,null,null,0);codec.start();
            MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
            int rate=format.getInteger(MediaFormat.KEY_SAMPLE_RATE),channels=format.getInteger(MediaFormat.KEY_CHANNEL_COUNT),encoding=AudioFormat.ENCODING_PCM_16BIT;
            ByteArrayOutputStream raw=new ByteArrayOutputStream();DataOutputStream pcm=new DataOutputStream(raw);
            boolean inputDone=false,outputDone=false;long deadline=System.nanoTime()+30_000_000_000L;
            while(!outputDone&&System.nanoTime()<deadline&&!cancelled.getAsBoolean()){
                if(!inputDone){int i=codec.dequeueInputBuffer(5000);if(i>=0){
                    ByteBuffer b=codec.getInputBuffer(i);b.clear();int n=extractor.readSampleData(b,0);
                    if(n<0){codec.queueInputBuffer(i,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);inputDone=true;}
                    else{codec.queueInputBuffer(i,0,n,extractor.getSampleTime(),0);extractor.advance();}
                }}
                int i=codec.dequeueOutputBuffer(info,5000);
                if(i==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
                    MediaFormat out=codec.getOutputFormat();rate=out.getInteger(MediaFormat.KEY_SAMPLE_RATE);channels=out.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    encoding=out.containsKey(MediaFormat.KEY_PCM_ENCODING)?out.getInteger(MediaFormat.KEY_PCM_ENCODING):AudioFormat.ENCODING_PCM_16BIT;
                }else if(i>=0){
                    ByteBuffer b=codec.getOutputBuffer(i);
                    if(info.size>0&&(info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0){
                        if(channels<1||channels>8||rate<8000||rate>192000)throw new IOException("Unsupported sample format");
                        b.order(ByteOrder.LITTLE_ENDIAN);b.position(info.offset);b.limit(info.offset+info.size);
                        int bytes=encoding==AudioFormat.ENCODING_PCM_FLOAT?4:encoding==AudioFormat.ENCODING_PCM_16BIT?2:0;
                        if(bytes==0)throw new IOException("Unsupported PCM format");
                        while(b.remaining()>=channels*bytes){
                            float value=0;
                            for(int ch=0;ch<channels;ch++)value+=bytes==4?b.getFloat():b.getShort()/32768f;
                            value/=channels;if(!Float.isFinite(value))throw new IOException("Invalid sample waveform");
                            pcm.writeShort(Math.round(32767*Math.max(-1,Math.min(1,value))));
                            if(raw.size()>GeneratedPreviewCache.MAX_FRAMES*2)throw new IOException("Comparison sample too long");
                        }
                    }
                    outputDone=(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;codec.releaseOutputBuffer(i,false);
                }
            }
            if(cancelled.getAsBoolean())throw new InterruptedIOException("Cancelled");
            if(!outputDone||raw.size()==0)throw new IOException("Sample decoding failed");
            short[] samples=new short[raw.size()/2];ByteBuffer.wrap(raw.toByteArray()).order(ByteOrder.BIG_ENDIAN).asShortBuffer().get(samples);
            return new Recording.Clip(samples,rate);
        }catch(RuntimeException e){throw new IOException("Sample decoding failed",e);}
        finally{extractor.release();if(codec!=null)try{codec.release();}catch(Exception ignored){}}
    }
}

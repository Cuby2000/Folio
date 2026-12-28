package app.folio;
import android.content.Context;
import android.media.*;
import android.os.Build;
import java.io.*;
import java.nio.*;
import java.nio.file.Files;

/** Self-contained Ogg/Opus clips, with original PCM frame count for synchronization. */
final class OpusStorage implements Recording.Codec {
    private final Context context;
    private static final int RATE=48000;
    OpusStorage(Context context){this.context=context.getApplicationContext();}
    public boolean encode(File dest,Recording.Clip clip)throws IOException{
        if(Build.VERSION.SDK_INT<29||clip.rate<4000||clip.rate>192000||clip.pcm.length==0||clip.pcm.length>24000*600)return false;
        File ogg=File.createTempFile("folio-opus-",".ogg",context.getCacheDir());
        MediaCodec codec=null;MediaMuxer mux=null;boolean started=false;
        try{
            codec=MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_OPUS);
            MediaFormat format=MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_OPUS,RATE,1);
            format.setInteger(MediaFormat.KEY_BIT_RATE,32000);format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE,8192);
            codec.configure(format,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);codec.start();
            mux=new MediaMuxer(ogg.getPath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG);
            int index=0,track=-1,total=AudioResampling.frames(clip.pcm.length,clip.rate,RATE);boolean inDone=false,outDone=false;
            MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();long deadline=System.nanoTime()+30_000_000_000L;
            while(!outDone&&System.nanoTime()<deadline){
                if(!inDone){int i=codec.dequeueInputBuffer(5000);if(i>=0){
                    ByteBuffer b=codec.getInputBuffer(i).order(ByteOrder.LITTLE_ENDIAN);b.clear();
                    int n=Math.min(total-index,b.remaining()/2);
                    for(int j=0;j<n;j++)b.putShort(AudioResampling.sample(clip.pcm,index+j,clip.rate,RATE));
                    codec.queueInputBuffer(i,0,n*2,index*1000000L/RATE,n==0?MediaCodec.BUFFER_FLAG_END_OF_STREAM:0);index+=n;inDone=n==0;
                }}
                int i=codec.dequeueOutputBuffer(info,5000);
                if(i==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){track=mux.addTrack(codec.getOutputFormat());mux.start();started=true;}
                else if(i>=0){ByteBuffer b=codec.getOutputBuffer(i);
                    if(info.size>0&&(info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0&&started){b.position(info.offset);b.limit(info.offset+info.size);mux.writeSampleData(track,b,info);}
                    outDone=(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;codec.releaseOutputBuffer(i,false);
                }
            }
            if(!outDone||!started)return false;
            mux.stop();started=false;mux.release();mux=null;
            if(ogg.length()+8>=clip.pcm.length*2L)return false;
            try(DataOutputStream out=new DataOutputStream(new FileOutputStream(dest))){out.writeInt(Recording.MAGIC);out.writeInt(clip.pcm.length);Files.copy(ogg.toPath(),out);out.flush();}
            decode(dest,clip.rate,clip.pcm.length);return true;
        }catch(Exception|LinkageError e){dest.delete();return false;}
        finally{if(codec!=null)try{codec.release();}catch(Exception ignored){}if(mux!=null){if(started)try{mux.stop();}catch(Exception ignored){}try{mux.release();}catch(Exception ignored){}}ogg.delete();}
    }
    public Recording.Clip decode(File source,int rate,int frames)throws IOException{
        MediaExtractor extractor=new MediaExtractor();MediaCodec codec=null;
        try(FileInputStream input=new FileInputStream(source)){
            extractor.setDataSource(input.getFD(),8,source.length()-8);
            if(extractor.getTrackCount()!=1)throw new IOException("Invalid Opus track");
            MediaFormat format=extractor.getTrackFormat(0);extractor.selectTrack(0);
            codec=MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME));codec.configure(format,null,null,0);codec.start();
            MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();ByteArrayOutputStream raw=new ByteArrayOutputStream();
            boolean inDone=false,outDone=false;int hz=RATE;long deadline=System.nanoTime()+30_000_000_000L;
            while(!outDone&&System.nanoTime()<deadline){
                if(!inDone){int i=codec.dequeueInputBuffer(5000);if(i>=0){ByteBuffer b=codec.getInputBuffer(i);b.clear();int n=extractor.readSampleData(b,0);if(n<0){codec.queueInputBuffer(i,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);inDone=true;}else{codec.queueInputBuffer(i,0,n,extractor.getSampleTime(),0);extractor.advance();}}}
                int i=codec.dequeueOutputBuffer(info,5000);
                if(i==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){MediaFormat out=codec.getOutputFormat();hz=out.getInteger(MediaFormat.KEY_SAMPLE_RATE);if(out.getInteger(MediaFormat.KEY_CHANNEL_COUNT)!=1)throw new IOException("Expected mono");}
                else if(i>=0){ByteBuffer b=codec.getOutputBuffer(i);if(info.size>0){b.position(info.offset);b.limit(info.offset+info.size);byte[] data=new byte[info.size];b.get(data);raw.write(data);}outDone=(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;codec.releaseOutputBuffer(i,false);}
            }
            if(!outDone)throw new IOException("Opus decode timed out");
            short[] samples=new short[raw.size()/2];ByteBuffer.wrap(raw.toByteArray()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(samples);
            if(samples.length==0||Math.abs(samples.length/(double)hz-frames/(double)rate)>.12)throw new IOException("Opus duration mismatch");
            if(rate<4000||rate>192000||frames<1||frames>24000*600)throw new IOException("Invalid original PCM size");
            short[] pcm=new short[frames];for(int i=0;i<frames;i++)pcm[i]=AudioResampling.sample(samples,i,hz,rate);
            return new Recording.Clip(pcm,rate);
        }catch(Exception e){throw new IOException("Opus playback failed",e);}finally{extractor.release();if(codec!=null)try{codec.release();}catch(Exception ignored){}}
    }
}

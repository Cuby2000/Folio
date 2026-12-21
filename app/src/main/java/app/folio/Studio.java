package app.folio;

import android.content.Context;
import java.io.*;
import java.net.*;
import java.nio.file.Files;
import java.security.*;
import java.util.function.IntConsumer;

final class Studio {
    static final long SIZE=1569079808L;
    private static final String SHA="c75ace85fa79a897d2b0f6fa05aa9e5ffd6abb869e556f7cf66b35cf87ad12f1";
    private static final long LEGACY_SIZE=1823619584L;
    private static final String LEGACY_SHA="c4f49f4a1d2e15f5649a1e2f6af95e359f97088313a0c832a9d894f9aac44c51";
    private static final int CHUNK=64*1024*1024;
    private static final int CHUNKS=(int)((SIZE+CHUNK-1)/CHUNK);
    private static volatile Boolean bundledModel;
    private static String asset(int index){return String.format(java.util.Locale.ROOT,"studio/qwen-%03d.gguf",index);}
    private static long chunkSize(int index){return Math.min(CHUNK,SIZE-(long)index*CHUNK);}
    private static final String URL_MODEL="https://huggingface.co/sakasegawa/Qwen3-TTS-12Hz-1.7B-CustomVoice-GGUF/resolve/main/Qwen3-TTS-12Hz-1.7B-CustomVoice-Q5_K.gguf";
    private static volatile boolean loaded;
    private static native float[] render(String path,String text,String voice,String style,String language,int seed);
    private static native void release();
    private static native void cancel();
    static void stop(){if(loaded)cancel();}
    static void close(){if(loaded)release();}
    private static File target(Context c){return new File(c.getNoBackupFilesDir(),"studio-"+SHA+".gguf");}
    private static File legacy(Context c){return new File(c.getNoBackupFilesDir(),"studio-"+LEGACY_SHA+".gguf");}
    private static File file(Context c){return legacy(c).length()==LEGACY_SIZE?legacy(c):target(c);}
    static synchronized long preparedBytes(Context c){return target(c).length()+legacy(c).length();}
    static synchronized void removePrepared(Context c)throws IOException{VoiceStorage.erase(target(c));VoiceStorage.erase(legacy(c));VoiceStorage.erase(new File(target(c)+".part"));}
    static String previewModelKey(Context c){return file(c).getName();}
    static boolean installed(Context c){return legacy(c).length()==LEGACY_SIZE||target(c).length()==SIZE;}
    static boolean bundled(Context c){
        Boolean known=bundledModel;if(known!=null)return known;
        for(int i=0;i<CHUNKS;i++){
            try(android.content.res.AssetFileDescriptor afd=c.getAssets().openFd(asset(i))){
                if(afd.getLength()!=chunkSize(i)){bundledModel=false;return false;}
            }catch(IOException e){bundledModel=false;return false;}
        }
        bundledModel=true;return true;
    }
    private static InputStream bundledStream(Context c){
        return new InputStream(){
            int index=0;InputStream current;
            private boolean advance()throws IOException{
                if(current!=null){current.close();current=null;}
                if(index>=CHUNKS)return false;
                current=c.getAssets().open(asset(index++),android.content.res.AssetManager.ACCESS_STREAMING);
                return true;
            }
            @Override public int read(byte[] b,int off,int len)throws IOException{
                if(len==0)return 0;
                if(current==null&&!advance())return -1;
                while(true){
                    int n=current.read(b,off,len);
                    if(n>=0)return n;
                    if(!advance())return -1;
                }
            }
            @Override public int read()throws IOException{
                byte[] b=new byte[1];return read(b,0,1)<0?-1:b[0]&255;
            }
            @Override public void close()throws IOException{index=CHUNKS;if(current!=null){current.close();current=null;}}
        };
    }
    private static void copyVerified(InputStream in,File tmp,IntConsumer progress)throws Exception{
        MessageDigest digest=MessageDigest.getInstance("SHA-256");
        try(FileOutputStream out=new FileOutputStream(tmp)){
            byte[] buf=new byte[262144];long count=0;int last=0;progress.accept(0);
            for(int n;(n=in.read(buf))!=-1;){
                count+=n;if(count>SIZE)throw new IOException("Unexpected model size");
                out.write(buf,0,n);digest.update(buf,0,n);
                int pct=(int)(99*count/SIZE);if(pct!=last)progress.accept(last=pct);
            }
            out.getFD().sync();
        }
        String hash=String.format("%064x",new java.math.BigInteger(1,digest.digest()));
        if(tmp.length()!=SIZE||!SHA.equals(hash))throw new IOException("Model verification failed");
    }
    static synchronized void install(Context c,IntConsumer progress)throws Exception{
        if(installed(c)){progress.accept(100);return;}
        File target=target(c),tmp=new File(target+".part");
        if(tmp.exists()&&!tmp.delete())throw new IOException("Cannot remove incomplete model");
        if(target.getParentFile().getUsableSpace()<SIZE+150000000L)throw new IOException("Free at least 1.8 GB to prepare Ultra Natural Voices");
        try{
            if(bundled(c)){
                try(InputStream in=bundledStream(c)){
                    copyVerified(in,tmp,progress);
                }
            }else{
                IOException failure=null;
                for(int attempt=0;attempt<3;attempt++){
                    try{download(tmp,progress);failure=null;break;}
                    catch(IOException e){failure=e;if(tmp.exists())tmp.delete();if(attempt<2)Thread.sleep(1000L*(attempt+1));}
                }
                if(failure!=null)throw failure;
            }
            Files.move(tmp.toPath(),target.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            progress.accept(100);
        }finally{if(tmp.exists())tmp.delete();}
    }
    private static void download(File tmp,IntConsumer progress)throws Exception{
        URL url=new URL(URL_MODEL);
        for(int i=0;i<10;i++){
            if(!"https".equals(url.getProtocol()))throw new IOException("HTTPS required");
            HttpURLConnection conn=(HttpURLConnection)url.openConnection();
            conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(30000);conn.setReadTimeout(120000);
            conn.setRequestProperty("Accept-Encoding","identity");conn.setRequestProperty("User-Agent","Folio-Reader/1.19");
            try{
                int status=conn.getResponseCode();
                if(status>=300&&status<400){
                    String next=conn.getHeaderField("Location");if(next==null)throw new IOException("Missing model redirect");
                    url=new URL(url,next);continue;
                }
                if(status!=200)throw new IOException("Model server HTTP "+status);
                try(InputStream in=conn.getInputStream()){copyVerified(in,tmp,progress);}
                return;
            }finally{conn.disconnect();}
        }
        throw new IOException("Too many model redirects");
    }
    static Recording.Clip generate(Context c,Cast.Part p,float speed,int voiceStyle)throws IOException{
        if(!installed(c))throw new IOException("Prepare Ultra Natural Voices first");
        if(!loaded){System.loadLibrary("director");loaded=true;}
        if(!Director.supports(p.language))throw new IOException("Unsupported Ultra Natural language: "+p.language);
        String text="es".equals(p.language)?SpanishSpeech.prepare(p.text):p.text;
        float pace=VoiceStyle.pace(p.text,p.context,speed,voiceStyle);
        String style=p.direction+VoiceStyle.direction(voiceStyle,p.text,p.context)+(pace<.95f?" Speak slowly.":pace>1.05f?" Speak briskly.":"");
        float[] raw=render(file(c).getPath(),text,Director.speaker(p.voice),style,p.language,Director.seed(text));
        if(raw==null||raw.length==0)throw new IOException("Ultra Natural Voices synthesis failed");
        return new Recording.Clip(VoiceStyle.pcm(raw,24000,p.text,p.context,voiceStyle),24000);
    }
}

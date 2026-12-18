package app.folio;

import android.content.Context;
import java.io.*;
import java.net.*;
import java.nio.file.Files;
import java.security.*;
import java.util.function.IntConsumer;

final class Studio {
    static final long SIZE=1823619584L;
    private static final String SHA="c4f49f4a1d2e15f5649a1e2f6af95e359f97088313a0c832a9d894f9aac44c51";
    private static final String URL_MODEL="https://huggingface.co/sakasegawa/Qwen3-TTS-12Hz-1.7B-CustomVoice-GGUF/resolve/main/Qwen3-TTS-12Hz-1.7B-CustomVoice-Q6_K.gguf";
    private static volatile boolean loaded;
    private static native float[] render(String path,String text,String voice,String style,int seed);
    private static native void release();
    private static native void cancel();
    static void stop(){if(loaded)cancel();}
    static void close(){if(loaded)release();}
    private static File file(Context c){return new File(c.getNoBackupFilesDir(),"studio-"+SHA+".gguf");}
    static boolean installed(Context c){return file(c).length()==SIZE;}
    static synchronized void install(Context c,IntConsumer progress)throws Exception{
        if(installed(c))return;
        File target=file(c),tmp=new File(target+".part");
        if(target.getParentFile().getUsableSpace()+tmp.length()<SIZE+150000000L)throw new IOException("2 GB of free storage required");
        URL url=new URL(URL_MODEL);
        for(int i=0;i<7;i++){
            if(!"https".equals(url.getProtocol()))throw new IOException("HTTPS required");
            HttpURLConnection conn=(HttpURLConnection)url.openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(20000);conn.setReadTimeout(60000);
            conn.setRequestProperty("Accept-Encoding","identity");
            try{
                int status=conn.getResponseCode();
                if(status>=300&&status<400){url=new URL(url,conn.getHeaderField("Location"));continue;}
                if(status!=200)throw new IOException("HTTP "+status);
                MessageDigest digest=MessageDigest.getInstance("SHA-256");
                try(InputStream in=conn.getInputStream();FileOutputStream out=new FileOutputStream(tmp)){
                    byte[] buf=new byte[131072];
                    long count=0;int last=-1;
                    for(int n;(n=in.read(buf))!=-1;){
                        count+=n;
                        if(count>SIZE)throw new IOException("Unexpected size");
                        out.write(buf,0,n);digest.update(buf,0,n);
                        int pct=(int)(100*count/SIZE);
                        if(pct!=last)progress.accept(last=pct);
                    }
                    out.getFD().sync();
                }
                String hash=String.format("%064x",new java.math.BigInteger(1,digest.digest()));
                if(tmp.length()!=SIZE||!SHA.equals(hash))throw new IOException("Model verification failed");
                Files.move(tmp.toPath(),target.toPath());
                return;
            }finally{conn.disconnect();tmp.delete();}
        }
        throw new IOException("Too many redirects");
    }
    static Recording.Clip generate(Context c,Cast.Part p,float speed)throws IOException{
        if(!installed(c))throw new IOException("Download Qwen first");
        if(!loaded){System.loadLibrary("director");loaded=true;}
        String text=SpanishSpeech.prepare(p.text);
        String style=p.direction+(speed<.95f?" Speak slowly.":speed>1.05f?" Speak briskly.":"");
        float[] raw=render(file(c).getPath(),text,Director.speaker(p.voice),style,Director.seed(text));
        if(raw==null||raw.length==0)throw new IOException("Qwen synthesis failed");
        return new Recording.Clip(SpanishSpeech.transparent(raw),24000);
    }
}

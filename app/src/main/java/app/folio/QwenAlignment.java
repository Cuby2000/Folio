package app.folio;
import android.content.Context;
import com.k2fsa.sherpa.onnx.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.security.*;
import org.apache.commons.compress.archivers.tar.*;
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream;

/** Optional offline multilingual Parakeet-TDT recognition. No audio or text is uploaded. */
final class QwenAlignment {
    static final long SIZE=488251891L;
    static final String SHA="a2bc508667e1016024d4a335627c1f3d866a0b9e70a2279fed299b18e756e3d1";
    static final String URL="https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8.tar.bz2";
    static final String[] NAMES={"encoder.int8.onnx","decoder.int8.onnx","joiner.int8.onnx","tokens.txt"};
    static File dir(Context c){return new File(c.getNoBackupFilesDir(),"word-align-parakeet-v3");}
    static boolean installed(Context c){File root=dir(c);if(!new File(root,"ready").isFile())return false;for(String name:NAMES)if(!new File(root,name).isFile())return false;return true;}
    static synchronized void install(Context c,java.util.function.IntConsumer progress)throws Exception{
        if(installed(c))return;File root=dir(c);if(!root.isDirectory()&&!root.mkdirs())throw new IOException("Cannot create alignment folder");
        if(root.getUsableSpace()<1200000000L)throw new IOException("Need 1.2 GB temporary storage");
        File archive=new File(root,"model.part");
        try{
            HttpURLConnection con=(HttpURLConnection)new URL(URL).openConnection();con.setConnectTimeout(20000);con.setReadTimeout(60000);
            MessageDigest hash=MessageDigest.getInstance("SHA-256");
            try(InputStream in=con.getInputStream();FileOutputStream out=new FileOutputStream(archive)){
                byte[] b=new byte[65536];long count=0;int last=-1;
                for(int n;(n=in.read(b))!=-1;){count+=n;if(count>SIZE)throw new IOException("Unexpected model size");out.write(b,0,n);hash.update(b,0,n);int pct=(int)(100*count/SIZE);if(pct!=last)progress.accept(last=pct);}
                if(count!=SIZE||!String.format("%064x",new java.math.BigInteger(1,hash.digest())).equals(SHA))throw new IOException("Model verification failed");
            }finally{con.disconnect();}
            Set<String> found=new HashSet<>();
            try(TarArchiveInputStream tar=new TarArchiveInputStream(new BZip2CompressorInputStream(new FileInputStream(archive)))){
                TarArchiveEntry e;byte[] b=new byte[65536];
                while((e=tar.getNextTarEntry())!=null){String name=new File(e.getName()).getName();if(!e.isFile()||!Arrays.asList(NAMES).contains(name))continue;if(e.getSize()<=0||e.getSize()>650000000L||!found.add(name))throw new IOException("Invalid model archive");
                    try(FileOutputStream out=new FileOutputStream(new File(root,name))){for(int n;(n=tar.read(b))!=-1;)out.write(b,0,n);}
                }
            }
            if(found.size()!=NAMES.length)throw new IOException("Alignment model files missing");
            new File(root,"ready").createNewFile();
        }finally{archive.delete();}
    }
    private static OfflineRecognizer model;
    static synchronized WordTiming[] align(Context context,String text,Recording.Clip clip){
        if(!installed(context))return new WordTiming[0];
        OfflineStream stream=null;
        try{
            if(model==null){File root=dir(context);OfflineRecognizerConfig cfg=new OfflineRecognizerConfig();OfflineModelConfig mc=cfg.getModelConfig();OfflineTransducerModelConfig tc=mc.getTransducer();
                tc.setEncoder(new File(root,NAMES[0]).getPath());tc.setDecoder(new File(root,NAMES[1]).getPath());tc.setJoiner(new File(root,NAMES[2]).getPath());mc.setTokens(new File(root,NAMES[3]).getPath());mc.setModelType("nemo_transducer");mc.setNumThreads(2);model=new OfflineRecognizer(null,cfg);}
            float[] samples=new float[clip.pcm.length];for(int i=0;i<samples.length;i++)samples[i]=clip.pcm[i]/32768f;
            stream=model.createStream();stream.acceptWaveform(samples,clip.rate);model.decode(stream);OfflineRecognizerResult result=model.getResult(stream);
            return WordTiming.match(text,result.getTokens(),result.getTimestamps(),result.getDurations(),clip.rate,clip.pcm.length);
        }catch(Exception|LinkageError e){return new WordTiming[0];}finally{if(stream!=null)stream.release();}
    }
}

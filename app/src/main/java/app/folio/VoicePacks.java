package app.folio;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.security.*;
import java.util.function.IntConsumer;
import com.k2fsa.sherpa.onnx.*;

final class VoicePacks {
    static final int[] IDS={101,100,102,103};
    static final String[] NAMES={"Luna","Sol","Dave","Mihai"};
    static int pack(int id){return id>=10000?Catalog.of(id).base: id<100?0:id==101?100:id;}
    static int speaker(int id){return id>=10000?id-pack(id): id<100?id:id==101?1:0;}
    static int size(int id){return id>=10000?Catalog.of(id).bytes: id<100?87122924:id==103?18579724:id==102?18579718:21992219;}
    static String sha(int id){
        if(id>=10000)return Catalog.of(id).hash;
        switch(pack(id)){
            case 0:return "5f6a8865e90a6b847f0887488bd9fb19e0750bdb9b01a80ffb0b12f83ebae6d6";
            case 100:return "4c1b954ce52ea5f5454c9426b2c6b34818be471eabb1e78f7dc034f3a98eb2d0";
            case 102:return "5bcc8b713aca175a262c793454b46082d457054a1cbdc3d18590e0a7cb5cca5a";
            case 103:return "c9e05e272fb6b854ee9275726813a9b47de2711afd8af8c6c14b9af7151ec679";
            default:throw new IllegalArgumentException();
        }
    }
    static File file(File dir,int id){return new File(dir,id<100?"english.xz":pack(id)+".onnx");}
    static boolean installed(File dir,int id){return id<0 || file(dir,id).length()==size(id) ||
        (id<100 && new File(dir,"kokoro-v1-en8/model.int8.onnx").length()==114202993);}
    static synchronized void download(File dir,int id,IntConsumer progress) throws Exception {
        if(installed(dir,id))return;
        int key=pack(id);Catalog pack=Catalog.of(id);
        URL url=new URL(pack!=null?pack.source()+"/resolve/main/"+pack.key+".onnx":
            "https://raw.githubusercontent.com/Cuby2000/Folio/"+(id<100?"v1.4/downloads/voices/english.xz":"v1.2/downloads/voices/"+key+".onnx"));
        File partial=new File(dir,"voice-"+key+"-"+sha(id)+".part");
        if(partial.length()>size(id))partial.delete();
        if(dir.getUsableSpace()<size(id)-partial.length()+(id<100?150000000L:35000000L))throw new IOException("Not enough free storage");
        if(partial.length()==size(id)){verifyPartial(dir,id,partial);progress.accept(99);return;}
        for(int hop=0;hop<7;hop++){
            if(!"https".equals(url.getProtocol()))throw new IOException("Unsafe redirect");
            long offset=partial.length();
            HttpURLConnection con=(HttpURLConnection)url.openConnection();
            con.setConnectTimeout(15000);con.setReadTimeout(35000);con.setInstanceFollowRedirects(false);con.setRequestProperty("Accept-Encoding","identity");
            if(offset>0)con.setRequestProperty("Range","bytes="+offset+"-");
            try{
                int code=con.getResponseCode();
                if(code>=300&&code<400&&con.getHeaderField("Location")!=null){url=new URL(url,con.getHeaderField("Location"));continue;}
                if(code==206){
                    String range=con.getHeaderField("Content-Range");
                    if(range==null||!range.matches("bytes "+offset+"-[0-9]+/"+size(id)))throw new IOException("Host returned invalid byte range");
                }else if(code==200){offset=0;}
                else if(code==416&&offset>0){partial.delete();continue;}
                else throw new IOException("Host returned HTTP "+code);
                long read=offset;int previous=-1;
                try(InputStream in=con.getInputStream();FileOutputStream out=new FileOutputStream(partial,offset>0)){
                    byte[] bytes=new byte[65536];progress.accept((int)(read*99L/size(id)));
                    for(int n;(n=in.read(bytes))!=-1;){
                        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                        if(read+n>size(id)){out.close();partial.delete();throw new IOException("Voice file exceeds expected size");}
                        out.write(bytes,0,n);read+=n;int percent=(int)(read*99L/size(id));if(percent!=previous){progress.accept(percent);previous=percent;}
                    }
                    out.getFD().sync();
                }
                if(read!=size(id))throw new IOException("Voice file incomplete; retry to resume");
                verifyPartial(dir,id,partial);return;
            }finally{con.disconnect();}
        }
        throw new IOException("Too many redirects");
    }
    static void verifyPartial(File dir,int id,File partial)throws Exception{
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new FileInputStream(partial)){byte[] bytes=new byte[65536];for(int n;(n=in.read(bytes))!=-1;){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();md.update(bytes,0,n);}}
        StringBuilder hash=new StringBuilder();for(byte value:md.digest())hash.append(Integer.toHexString(256+(value&255)).substring(1));
        if(partial.length()!=size(id)||!sha(id).contentEquals(hash)){partial.delete();throw new IOException("Voice file checksum mismatch; retry");}
        Files.move(partial.toPath(),file(dir,id).toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
    }
    static String failure(Exception e){
        String msg=String.valueOf(e.getMessage());
        if(e instanceof SocketTimeoutException)return Ui.s(R.string.ui_the_voice_host_timed_out);
        if(e instanceof UnknownHostException || e instanceof SocketException)return Ui.s(R.string.ui_check_your_internet_connection);
        if(msg.contains("ENOSPC") || msg.contains("free storage"))return Ui.s(R.string.ui_free_up_storage_and_try_again);
        if(msg.startsWith("Host returned") || msg.startsWith("Voice file"))return msg+".";
        return Ui.s(R.string.ui_check_your_connection_and_storage_th);
    }
    static void store(File dir,int id,InputStream in,IntConsumer progress) throws Exception {
        File temp=File.createTempFile("voice",".part",dir);
        try{
            MessageDigest md=MessageDigest.getInstance("SHA-256");
            int read=0,percent=-1;
            try(FileOutputStream out=new FileOutputStream(temp)){
                byte[] bytes=new byte[65536];
                for(int n;(n=in.read(bytes))!=-1;){
                    if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                    read+=n;
                    if(read>size(id))throw new IOException("Voice file exceeds expected size");
                    md.update(bytes,0,n);out.write(bytes,0,n);
                    int p=(int)(read*99L/size(id));
                    if(p!=percent){progress.accept(p);percent=p;}
                }
                out.getFD().sync();
            }
            StringBuilder hash=new StringBuilder();
            for(byte b:md.digest())hash.append(Integer.toHexString(256+(b&255)).substring(1));
            if(read!=size(id) || !sha(id).contentEquals(hash))throw new IOException("Voice file incomplete or changed");
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            Files.move(temp.toPath(),file(dir,id).toPath(),StandardCopyOption.ATOMIC_MOVE);
        }finally{temp.delete();}
    }
    static OfflineTts create(File data,File models,int id){
        OfflineTtsConfig config=new OfflineTtsConfig();
        config.getModel().setNumThreads(3);
        OfflineTtsVitsModelConfig v=config.getModel().getVits();
        v.setModel(file(models,id).getAbsolutePath());
        v.setTokens(new File(data,pack(id)+".txt").getAbsolutePath());
        v.setDataDir(new File(data,"espeak-ng-data").getAbsolutePath());
        return new OfflineTts(null,config);
    }
}

package app.folio;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.security.*;
import java.util.function.IntConsumer;
import com.k2fsa.sherpa.onnx.*;

final class VoicePacks {
    static final int[] IDS={101,100,102,103};
    static final String[] NAMES={"Sol","Luna","Dave","Mihai"};
    static int pack(int id){if(id==230)return 230;if(PremiumVoice.is(id))return 200;return id>=10000?Catalog.of(id).base: id<100?0:id==101?100:id;}
    static int speaker(int id){if(id==230)return 0;if(PremiumVoice.is(id))return PremiumVoice.sid(id);return id>=10000?id-pack(id): id<100?id:id==101?1:0;}
    static int size(int id){if(id==230)return 85900000;if(PremiumVoice.is(id))return 128774318;return id>=10000?Catalog.of(id).bytes: id<100?87122924:id==103?18579724:id==102?18579718:21992219;}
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
    static boolean installed(File dir,int id){return id<0 || id==230 || PremiumVoice.is(id) || file(dir,id).length()==size(id) ||
        (id<100 && new File(dir,"kokoro-v1-en8/model.int8.onnx").length()==114202993);}
    static synchronized void download(File dir,int id,IntConsumer progress) throws Exception {
        if(installed(dir,id))return;
        int key=pack(id);
        Catalog pack=Catalog.of(id);
        URL url=new URL(pack!=null?pack.source()+"/resolve/main/"+pack.key+".onnx":
            "https://raw.githubusercontent.com/Cuby2000/Folio/"+
            (id<100?"v1.4/downloads/voices/english.xz":"v1.2/downloads/voices/"+key+".onnx"));
        File partial=new File(dir,"pack-"+key+".part");
        if(partial.length()>=size(id))Files.deleteIfExists(partial.toPath());
        long resume=partial.length();
        if(dir.getUsableSpace()<size(id)-resume+(id<100?150000000L:35000000L))
            throw new IOException("Not enough free storage");
        for(int hop=0;hop<7;hop++){
            if(!"https".equals(url.getProtocol()))throw new IOException("Unsafe redirect");
            HttpURLConnection con=(HttpURLConnection)url.openConnection();
            con.setConnectTimeout(15000);con.setReadTimeout(35000);
            con.setInstanceFollowRedirects(false);
            con.setRequestProperty("Accept-Encoding","identity");
            if(resume>0)con.setRequestProperty("Range","bytes="+resume+"-");
            try{
                int code=con.getResponseCode();
                if(code>=300 && code<400 && con.getHeaderField("Location")!=null){
                    url=new URL(url,con.getHeaderField("Location"));continue;
                }
                if(code==416&&resume>0){Files.deleteIfExists(partial.toPath());resume=0;continue;}
                boolean append=code==206&&resume>0&&String.valueOf(con.getHeaderField("Content-Range")).startsWith("bytes "+resume+"-");
                if(!append&&code!=200)throw new IOException("Host returned HTTP "+code);
                try(InputStream stream=con.getInputStream();FileOutputStream out=new FileOutputStream(partial,append)){
                    long total=append?resume:0;
                    byte[] buffer=new byte[65536];int last=-1;
                    for(int n;(n=stream.read(buffer))!=-1;){
                        total+=n;
                        if(total>size(id))throw new IOException("Voice file exceeds expected size");
                        out.write(buffer,0,n);
                        int pct=(int)(total*98/size(id));
                        if(last!=pct){progress.accept(pct);last=pct;}
                    }
                    if(total!=size(id))throw new IOException("Voice file incomplete");
                }
                // Publish only after verifying the entire resumed file against the pinned hash.
                try(InputStream full=new FileInputStream(partial)){store(dir,id,full,pct->{});}
                finally{Files.deleteIfExists(partial.toPath());}
                progress.accept(100);
                return;
            }finally{con.disconnect();}
        }
        throw new IOException("Too many redirects");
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

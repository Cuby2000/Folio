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
    static int pack(int id){return id<100?0:id==101?100:id;}
    static int speaker(int id){return id<100?id:id==101?1:0;}
    static int size(int id){return id<100?87122924:id==103?18579724:id==102?18579718:21992219;}
    static String sha(int id){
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
    static void download(File dir,int id,IntConsumer progress) throws Exception {
        int key=pack(id);
        URL url=new URL("https://raw.githubusercontent.com/Cuby2000/Folio/"+
            (id<100?"v1.4/downloads/voices/english.xz":"v1.2/downloads/voices/"+key+".onnx"));
        HttpURLConnection con=(HttpURLConnection)url.openConnection();
        con.setConnectTimeout(15000);con.setReadTimeout(25000);
        con.setInstanceFollowRedirects(false);
        try{
            if(con.getResponseCode()!=200)throw new IOException("Download unavailable");
            try(InputStream stream=con.getInputStream()){store(dir,id,stream,progress);}
        }finally{con.disconnect();}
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
                    if(read>size(id))throw new IOException();
                    md.update(bytes,0,n);out.write(bytes,0,n);
                    int p=(int)(read*100L/size(id));
                    if(p!=percent){progress.accept(p);percent=p;}
                }
                out.getFD().sync();
            }
            StringBuilder hash=new StringBuilder();
            for(byte b:md.digest())hash.append(Integer.toHexString(256+(b&255)).substring(1));
            if(read!=size(id) || !sha(id).contentEquals(hash))throw new IOException("Incomplete voice");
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

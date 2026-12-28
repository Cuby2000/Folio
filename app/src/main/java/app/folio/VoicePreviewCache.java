package app.folio;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.BooleanSupplier;

/** Persistent, bounded cache of short stock comparison clips, independent of model downloads. */
final class VoicePreviewCache {
    static final long MAX_BYTES=3_000_000, BUDGET=80_000_000;
    static final String VERSION="v1";
    static File cached(File root,int id){
        File file=new File(root,VERSION+"-"+id+".mp3");
        if(valid(file)){file.setLastModified(System.currentTimeMillis());return file;}
        if(file.exists())file.delete();
        return null;
    }
    static boolean valid(File f){
        if(!f.isFile()||f.length()<1000||f.length()>MAX_BYTES)return false;
        try(InputStream in=new FileInputStream(f)){
            int a=in.read(),b=in.read(),c=in.read();
            return a=='I'&&b=='D'&&c=='3'||a==255&&(b&224)==224;
        }catch(IOException e){return false;}
    }
    static File save(File root,int id,InputStream in,BooleanSupplier canceled)throws IOException{
        if(!root.isDirectory()&&!root.mkdirs()&&!root.isDirectory())throw new IOException("Cannot open sample cache");
        File dest=new File(root,VERSION+"-"+id+".mp3");
        File temp=File.createTempFile("preview-",".part",root);
        try{
            long total=0;
            try(FileOutputStream out=new FileOutputStream(temp)){
                byte[] buf=new byte[16384];
                for(int n;(n=in.read(buf))!=-1;){
                    if(canceled.getAsBoolean()||Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                    total+=n;if(total>MAX_BYTES)throw new IOException("Voice sample too large");
                    out.write(buf,0,n);
                }
                out.getFD().sync();
            }
            if(!valid(temp))throw new IOException("Invalid voice sample");
            synchronized(VoicePreviewCache.class){
                Files.move(temp.toPath(),dest.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
                dest.setLastModified(System.currentTimeMillis());trim(root,dest);
            }
            return dest;
        }finally{temp.delete();}
    }
    private static void trim(File root,File keep){
        File[] files=root.listFiles(f->f.isFile()&&f.getName().endsWith(".mp3"));
        if(files==null)return;
        Arrays.sort(files,Comparator.comparingLong(File::lastModified));
        long bytes=0;for(File f:files)bytes+=f.length();
        for(File f:files){
            if(bytes<=BUDGET)break;
            if(f.equals(keep))continue;
            long n=f.length();if(f.delete())bytes-=n;
        }
    }
    static File fetch(File root,int id,URL url,BooleanSupplier canceled)throws IOException{
        File ready=cached(root,id);if(ready!=null)return ready;
        for(int hop=0;hop<6;hop++){
            if(canceled.getAsBoolean())throw new InterruptedIOException();
            if(!"https".equals(url.getProtocol()))throw new IOException("Unsafe preview redirect");
            HttpURLConnection con=(HttpURLConnection)url.openConnection();
            con.setConnectTimeout(12000);con.setReadTimeout(15000);con.setInstanceFollowRedirects(false);
            con.setRequestProperty("Accept-Encoding","identity");
            try{
                int code=con.getResponseCode();
                if(code>=300&&code<400&&con.getHeaderField("Location")!=null){url=new URL(url,con.getHeaderField("Location"));continue;}
                if(code!=200)throw new IOException("Sample unavailable (HTTP "+code+")");
                if(con.getContentLengthLong()>MAX_BYTES)throw new IOException("Voice sample too large");
                try(InputStream in=con.getInputStream()){return save(root,id,in,canceled);}
            }finally{con.disconnect();}
        }
        throw new IOException("Too many sample redirects");
    }
}

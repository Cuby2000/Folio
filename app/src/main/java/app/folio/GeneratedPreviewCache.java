package app.folio;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.zip.CRC32;

/** Persistent device-local generated comparison clips, independent of books and downloaded models. */
final class GeneratedPreviewCache {
    static final long BUDGET=120_000_000L;
    static final int MAX_FRAMES=6_000_000;
    private static final int MAGIC=0x46565031; // FVP1
    private static final int HEADER=16;
    static final class Audio {
        final int rate;final short[] pcm;
        Audio(int rate,short[] pcm){this.rate=rate;this.pcm=pcm;}
    }
    static String key(String... fields){
        try{
            MessageDigest digest=MessageDigest.getInstance("SHA-256");
            digest.update("folio-preview-pcm-v1".getBytes(StandardCharsets.UTF_8));
            // Length-prefixed fields avoid collisions with separators in spoken text or directions.
            for(String field:fields){
                if(field==null){digest.update(new byte[]{-1,-1,-1,-1});continue;}
                byte[] bytes=field.getBytes(StandardCharsets.UTF_8);int n=bytes.length;
                digest.update(new byte[]{(byte)(n>>>24),(byte)(n>>>16),(byte)(n>>>8),(byte)n});digest.update(bytes);
            }
            StringBuilder out=new StringBuilder(64);for(byte b:digest.digest())out.append(Character.forDigit((b>>>4)&15,16)).append(Character.forDigit(b&15,16));return out.toString();
        }catch(NoSuchAlgorithmException impossible){throw new AssertionError(impossible);}
    }
    static File file(File root,String key){
        if(key==null||!key.matches("[0-9a-f]{64}"))throw new IllegalArgumentException("Invalid preview key");
        return new File(root,key+".fvp");
    }
    private static boolean valid(int rate,int frames){return rate>=4000&&rate<=192000&&frames>0&&frames<=MAX_FRAMES;}
    static synchronized Audio read(File root,String key){
        File f=file(root,key);
        if(!f.isFile())return null;
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(f)))){
            if(in.readInt()!=MAGIC)throw new IOException("Unexpected cache version");
            int rate=in.readInt(),frames=in.readInt(),checksum=in.readInt();
            if(!valid(rate,frames)||f.length()!=HEADER+2L*frames)throw new IOException("Invalid clip");
            short[] pcm=new short[frames];CRC32 crc=new CRC32();
            for(int i=0;i<frames;i++){short sample=in.readShort();pcm[i]=sample;crc.update((sample>>>8)&255);crc.update(sample&255);}
            if((int)crc.getValue()!=checksum)throw new IOException("Corrupt preview");
            f.setLastModified(System.currentTimeMillis());return new Audio(rate,pcm);
        }catch(IOException e){f.delete();return null;}
    }
    static synchronized void save(File root,String key,Audio audio)throws IOException{save(root,key,audio,BUDGET);}
    static synchronized void save(File root,String key,Audio audio,long budget)throws IOException{
        if(!valid(audio.rate,audio.pcm.length))throw new IOException("Invalid preview bounds");
        if(!root.isDirectory()&&!root.mkdirs()&&!root.isDirectory())throw new IOException("Preview cache unavailable");
        File dest=file(root,key),tmp=File.createTempFile("sample-",".part",root);
        try{
            CRC32 crc=new CRC32();for(short s:audio.pcm){crc.update((s>>>8)&255);crc.update(s&255);}
            try(FileOutputStream raw=new FileOutputStream(tmp);DataOutputStream out=new DataOutputStream(new BufferedOutputStream(raw))){
                out.writeInt(MAGIC);out.writeInt(audio.rate);out.writeInt(audio.pcm.length);out.writeInt((int)crc.getValue());
                for(short s:audio.pcm)out.writeShort(s);
                out.flush();raw.getFD().sync();
            }
            Files.move(tmp.toPath(),dest.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            dest.setLastModified(System.currentTimeMillis());trim(root,dest,budget);
        }finally{tmp.delete();}
    }
    private static void trim(File root,File keep,long budget){
        File[] files=root.listFiles(f->f.isFile()&&f.getName().endsWith(".fvp"));if(files==null)return;
        Arrays.sort(files,Comparator.comparingLong(File::lastModified));long bytes=0;for(File f:files)bytes+=f.length();
        for(File f:files){if(bytes<=budget)break;if(f.equals(keep))continue;long n=f.length();if(f.delete())bytes-=n;}
    }
}

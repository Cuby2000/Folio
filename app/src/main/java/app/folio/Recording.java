package app.folio;

import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;

/** One immutable rendition per book, voice, speed and sentence layout. */
final class Recording {
    static final String PREFIX="audio-";
    final File dir;
    final String book,title,voice;
    final float speed;
    final int total;
    volatile int hz;
    static final class Clip {
        final short[] pcm;
        final int rate;
        Clip(short[] pcm,int rate){this.pcm=pcm;this.rate=rate;}
    }
    static String key(String book,String voice,float speed,List<String> lines){
        try{
            MessageDigest md=MessageDigest.getInstance("SHA-256");
            for(String s:new String[]{book,voice,Float.toString(speed)}){
                md.update(s.getBytes("UTF-8"));md.update((byte)0);
            }
            for(String s:lines){md.update(s.getBytes("UTF-8"));md.update((byte)0);}
            return PREFIX+UUID.nameUUIDFromBytes(md.digest());
        }catch(Exception e){throw new IllegalStateException(e);}
    }
    Recording(File root,String book,String title,String voice,float speed,int count,String layout){
        this.book=book;this.title=title;this.voice=voice;this.speed=speed;total=count;
        dir=new File(root,key(book,voice,speed,Collections.singletonList(layout)));
    }
    Recording(File dir)throws IOException{
        this.dir=dir;
        try(DataInputStream in=new DataInputStream(new FileInputStream(new File(dir,"info")))){
            book=in.readUTF();title=in.readUTF();voice=in.readUTF();speed=in.readFloat();total=in.readInt();hz=in.readInt();
            if(hz<4000 || hz>192000 || total<1)throw new IOException("Invalid recording");
        }
    }
    static List<Recording> all(File root){
        List<Recording> out=new ArrayList<>();
        File[] dirs=root.listFiles();
        if(dirs!=null)for(File dir:dirs)if(dir.getName().startsWith(PREFIX)){
            try{out.add(new Recording(dir));}catch(IOException ignored){}
        }
        out.sort(Comparator.comparingLong((Recording r)->r.dir.lastModified()).reversed());
        return out;
    }
    File part(int index){return new File(dir,index+".pcm");}
    int[] indices(){
        String[] names=dir.list();
        if(names==null)return new int[0];
        return Arrays.stream(names).filter(s->s.matches("[0-9]{1,9}\\.pcm")).mapToInt(s->Integer.parseInt(s.substring(0,s.length()-4))).filter(i->i>=0&&i<total).sorted().toArray();
    }
    long bytes(int[] order){
        long size=0;
        for(int i:order)size+=part(i).length();
        return size;
    }
    void init(int rate)throws IOException{
        if(!dir.isDirectory() && !dir.mkdirs())throw new IOException("Cannot create recording");
        File info=new File(dir,"info");
        if(info.isFile()){
            if(hz==0)hz=new Recording(dir).hz;
            if(hz!=rate)throw new IOException("Incompatible sample rate");
            return;
        }
        File tmp=new File(dir,"info.tmp");
        try(DataOutputStream out=new DataOutputStream(new FileOutputStream(tmp))){
            out.writeUTF(book);out.writeUTF(title.substring(0,Math.min(title.length(),1024)));
            out.writeUTF(voice);out.writeFloat(speed);out.writeInt(total);out.writeInt(rate);
        }
        Files.move(tmp.toPath(),info.toPath(),StandardCopyOption.ATOMIC_MOVE);
        hz=rate;
    }
    // All filesystem changes are serialized, including deletion during synthesis.
    private static final Object MUTEX=new Object();
    static volatile long epoch;
    void save(int index,Clip clip,long ticket)throws IOException{
        synchronized(MUTEX){
            if(ticket!=epoch || part(index).exists())return;
            if(index<0 || index>=total || clip.pcm.length==0)throw new IOException("Invalid audio");
            init(clip.rate);
            if(dir.getUsableSpace()<32L*1024*1024+clip.pcm.length*2L)throw new IOException("Storage low");
            File temp=new File(dir,"writing.tmp");
            try{
                try(FileOutputStream out=new FileOutputStream(temp)){
                    ByteBuffer buffer=ByteBuffer.allocate(32768).order(ByteOrder.LITTLE_ENDIAN);
                    for(int i=0;i<clip.pcm.length;i+=16384){
                        int n=Math.min(16384,clip.pcm.length-i);
                        buffer.asShortBuffer().put(clip.pcm,i,n);out.write(buffer.array(),0,n*2);
                    }
                    out.getFD().sync();
                }
                Files.move(temp.toPath(),part(index).toPath(),StandardCopyOption.ATOMIC_MOVE);
            }finally{temp.delete();}
        }
    }
    Clip read(int index)throws IOException{
        if(!part(index).isFile())return null;
        if(hz==0)hz=new Recording(dir).hz;
        byte[] raw=Files.readAllBytes(part(index).toPath());
        if(raw.length==0 || raw.length%2!=0)throw new IOException("Incomplete audio");
        short[] pcm=new short[raw.length/2];
        ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(pcm);
        return new Clip(pcm,hz);
    }
    void delete()throws IOException{
        synchronized(MUTEX){
            epoch++;
            File[] files=dir.listFiles();
            if(files!=null)for(File file:files)if(!file.getName().equals("info"))Files.delete(file.toPath());
            Files.deleteIfExists(new File(dir,"info").toPath());
            Files.deleteIfExists(dir.toPath());
        }
    }
    void wav(OutputStream out,int[] order)throws IOException{
        long length=bytes(order);
        if(length==0 || length>0xffffffffL-36)throw new IOException("WAV must be between 1 byte and 4 GB");
        ByteBuffer h=ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        h.putInt(0x46464952).putInt((int)(36+length)).putInt(0x45564157).putInt(0x20746d66).putInt(16);
        h.putShort((short)1).putShort((short)1).putInt(hz).putInt(2*hz).putShort((short)2).putShort((short)16);
        h.putInt(0x61746164).putInt((int)length);out.write(h.array());
        for(int i:order)Files.copy(part(i).toPath(),out);
    }
}

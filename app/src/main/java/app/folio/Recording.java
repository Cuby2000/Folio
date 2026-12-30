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
    interface Codec {boolean encode(File dest,Clip clip)throws IOException;Clip decode(File source,int rate,int frames)throws IOException;}
    static volatile Codec codec;
    static final int MAGIC=0x464F5031;
    boolean isQwen(){return voice.startsWith("Character cast · Qwen")||voice.startsWith("Single narrator · Qwen");}
    static final String BIBLE_SUFFIX=" · Bible verses v2";
    private static final int BIBLE_RATE=24000;
    boolean bibleAudio(){return voice.endsWith(BIBLE_SUFFIX)||voice.endsWith(" · Bible verses v1");}
    static Clip bibleSilence(){return new Clip(new short[BIBLE_RATE/20],BIBLE_RATE);}
    static Clip bibleRate(Clip clip){
        if(clip.rate==BIBLE_RATE)return clip;
        double step=clip.rate/(double)BIBLE_RATE;
        short[] pcm=new short[Math.max(1,(int)Math.round(clip.pcm.length/step))];
        for(int i=0;i<pcm.length;i++){
            double point=Math.min(clip.pcm.length-1,i*step);
            int first=(int)point,next=Math.min(first+1,clip.pcm.length-1);
            pcm[i]=(short)Math.round(clip.pcm[first]+(clip.pcm[next]-clip.pcm[first])*(point-first));
        }
        return new Clip(pcm,BIBLE_RATE);
    }
    static final class Clip {
        final short[] pcm;
        final int rate;
        WordTiming[] words=new WordTiming[0];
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
        return Arrays.stream(names).mapToInt(this::partIndex).filter(this::hasPart).sorted().toArray();
    }
    private int partIndex(String name){
        if(!name.endsWith(".pcm"))return -1;
        try{
            int index=Integer.parseInt(name.substring(0,name.length()-4));
            return name.equals(index+".pcm")?index:-1;
        }catch(NumberFormatException e){return -1;}
    }
    // Cheap structural validation; a decoder still verifies compressed audio at playback.
    boolean hasPart(int index){
        if(index<0||index>=total)return false;
        File file=part(index);long size=file.length();
        if(!file.isFile()||size==0)return false;
        try{return compressedFrames(file)>=0||size%2==0;}catch(IOException e){return false;}
    }
    long bytes(int[] order){
        long size=0;
        for(int i:order)if(hasPart(i))size+=part(i).length();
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
    void save(int index,Clip clip,long ticket)throws IOException{save(index,clip,ticket,true);}
    // Live playback never waits for slow encoding. A bounded worker optimizes
    // raw audio after it is durably saved; the full generation job also optimizes
    // anything left over if the device is busy or the app stops.
    private static final java.util.concurrent.ThreadPoolExecutor compression=new java.util.concurrent.ThreadPoolExecutor(
        1,1,30,java.util.concurrent.TimeUnit.SECONDS,new java.util.concurrent.ArrayBlockingQueue<>(64),
        task->{Thread thread=new Thread(task,"Folio audio compression");thread.setDaemon(true);return thread;},
        new java.util.concurrent.ThreadPoolExecutor.DiscardPolicy());
    void saveLive(int index,Clip clip,long ticket)throws IOException{
        save(index,clip,ticket,false);
        if(codec!=null)compression.execute(()->{try{optimize(index,ticket);}catch(IOException|RuntimeException|LinkageError ignored){}});
    }
    private void save(int index,Clip clip,long ticket,boolean compress)throws IOException{
        File temp;
        synchronized(MUTEX){
            if(ticket!=epoch)return;
            if(index<0 || index>=total || clip.pcm.length==0)throw new IOException("Invalid audio");
            if(hasPart(index))return;
            init(clip.rate);
            if(dir.getUsableSpace()<32L*1024*1024+clip.pcm.length*2L)throw new IOException("Storage low");
            temp=File.createTempFile("writing-", ".tmp", dir);
        }
        try{
            // MediaCodec may be slow. Don't hold the playback/read lock during encoding.
            if(!compress||!tryEncode(temp,clip)){
                try(FileOutputStream out=new FileOutputStream(temp)){
                    ByteBuffer buffer=ByteBuffer.allocate(32768).order(ByteOrder.LITTLE_ENDIAN);
                    for(int i=0;i<clip.pcm.length;i+=16384){
                        int n=Math.min(16384,clip.pcm.length-i);
                        buffer.asShortBuffer().put(clip.pcm,i,n);out.write(buffer.array(),0,n*2);
                    }
                    out.getFD().sync();
                }
            }
            synchronized(MUTEX){
                if(ticket==epoch&&!hasPart(index)){
                    // Only replace invalid segments after the replacement has finished writing.
                    Files.deleteIfExists(timings(index).toPath());
                    Files.move(temp.toPath(),part(index).toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }finally{temp.delete();}
    }
    // All engines use the same compatible compressed format. If the device encoder
    // is unavailable or fails, write PCM instead of losing the completed sentence.
    static boolean tryEncode(File temp,Clip clip){
        Codec encoder=codec;
        if(encoder==null)return false;
        try{return encoder.encode(temp,clip);}
        catch(IOException|RuntimeException|LinkageError e){return false;}
    }
    int compressedFrames(File file)throws IOException{
        long size=file.length();
        if(size<4)return -1;
        try(DataInputStream in=new DataInputStream(new FileInputStream(file))){
            if(in.readInt()!=MAGIC)return -1;
            if(size<12)throw new IOException("Incomplete compressed audio");
            int count=in.readInt();if(count<=0||count>24000*600)throw new IOException("Invalid compressed audio");
            if(in.readInt()!=0x4f676753)throw new IOException("Invalid Ogg header");
            return count;
        }
    }
    long pcmBytes(int index)throws IOException{if(!hasPart(index))return 0;File file=part(index);int frames=compressedFrames(file);return frames<0?file.length():2L*frames;}
    File timings(int index){return new File(dir,index+".words");}
    void saveWords(int index,WordTiming[] words,long ticket)throws IOException{
        if(words.length==0)return;
        synchronized(MUTEX){if(ticket==epoch&&hasPart(index))WordTiming.write(timings(index),words);}
    }
    Clip read(int index)throws IOException{
        synchronized(MUTEX){
            File file=part(index);if(!hasPart(index))return null;
            if(hz==0)hz=new Recording(dir).hz;
            int frames=compressedFrames(file);
            if(frames>=0){if(codec==null)throw new IOException("Compressed audio decoder unavailable");Clip clip=codec.decode(file,hz,frames);clip.words=WordTiming.read(timings(index));return clip;}
            byte[] raw=Files.readAllBytes(file.toPath());
            if(raw.length==0 || raw.length%2!=0)throw new IOException("Incomplete audio");
            short[] pcm=new short[raw.length/2];ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(pcm);
            Clip clip=new Clip(pcm,hz);clip.words=WordTiming.read(timings(index));return clip;
        }
    }
    void optimize(int index,long ticket)throws IOException{
        File file=part(index),temp;Clip clip;
        synchronized(MUTEX){
            if(codec==null||ticket!=epoch||!hasPart(index)||compressedFrames(file)>=0)return;
            clip=read(index);temp=File.createTempFile("compress-", ".tmp", dir);
        }
        try{
            if(tryEncode(temp,clip)&&temp.length()<file.length()){
                Clip check;
                try{check=codec.decode(temp,clip.rate,clip.pcm.length);}
                catch(IOException|RuntimeException|LinkageError e){return;}
                synchronized(MUTEX){
                    if(check.pcm.length==clip.pcm.length&&ticket==epoch&&hasPart(index)&&compressedFrames(file)<0)
                        Files.move(temp.toPath(),file.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }finally{temp.delete();}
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
        long length=0;for(int i:order)length+=pcmBytes(i);
        if(length==0 || length>0xffffffffL-36)throw new IOException("WAV must be between 1 byte and 4 GB");
        ByteBuffer h=ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        h.putInt(0x46464952).putInt((int)(36+length)).putInt(0x45564157).putInt(0x20746d66).putInt(16);
        h.putShort((short)1).putShort((short)1).putInt(hz).putInt(2*hz).putShort((short)2).putShort((short)16);
        h.putInt(0x61746164).putInt((int)length);out.write(h.array());
        for(int i:order){
            Clip clip=read(i);if(clip==null)throw new IOException("Missing audio");
            ByteBuffer buf=ByteBuffer.allocate(32768).order(ByteOrder.LITTLE_ENDIAN);
            for(int j=0;j<clip.pcm.length;j+=16384){int n=Math.min(16384,clip.pcm.length-j);buf.asShortBuffer().put(clip.pcm,j,n);out.write(buf.array(),0,n*2);}
        }
    }
}

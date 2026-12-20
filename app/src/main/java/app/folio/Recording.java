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
    static volatile Compressor compressor;
    interface Compressor {void encode(File file,Clip clip)throws IOException;Clip decode(File file,int rate,int samples)throws IOException;}
    List<String> source=Collections.emptyList();
    Recording withText(List<String> lines){source=lines;return this;}
    File timingFile(int i){return new File(dir,i+".timing");}
    SpeechTiming timing(int i,String text,int samples){
        try{SpeechTiming saved=SpeechTiming.read(timingFile(i));if(saved.starts.length>0||text.trim().isEmpty())return saved;return SpeechTiming.estimate(text,samples,saved.scene);}catch(IOException ignored){return SpeechTiming.estimate(text,samples,"");}
    }
    String scene(int i){try{return SpeechTiming.read(timingFile(i)).scene;}catch(IOException e){return null;}}
    private SpeechTiming makeTiming(int index,int samples){
        String text=index<source.size()?source.get(index):"";
        SoundScenes.Track track=index<source.size()?SoundScenes.choose(source,index,false):null;
        return SpeechTiming.estimate(text,samples,track==null?"":track.id);
    }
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
    File pcm(int index){return new File(dir,index+".pcm");}
    File opus(int index){return new File(dir,index+".opus");}
    File part(int index){File compressed=opus(index);return compressed.isFile()&&compressed.length()>0?compressed:pcm(index);}
    boolean hasAudio(int index){File p=part(index);return p.isFile()&&p.length()>0;}
    void removeInvalid(int index)throws IOException{synchronized(MUTEX){for(File f:new File[]{pcm(index),opus(index)})if(f.isFile()&&f.length()==0)Files.delete(f.toPath());}}
    int[] indices(){
        String[] names=dir.list();
        if(names==null)return new int[0];
        return Arrays.stream(names).filter(s->s.matches("[0-9]+[.](pcm|opus)")).mapToInt(s->Integer.parseInt(s.substring(0,s.indexOf('.')))).filter(i->i>=0&&i<total&&hasAudio(i)).distinct().sorted().toArray();
    }
    long bytes(int[] order){
        long size=0;
        for(int i:order)size+=opus(i).length()+pcm(i).length()+timingFile(i).length();
        return size;
    }
    long pcmBytes(int[] order)throws IOException{
        long size=0;for(int i:order)size+=opus(i).isFile()&&opus(i).length()>0?2L*SpeechTiming.read(timingFile(i)).samples:pcm(i).length();return size;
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
            if(ticket!=epoch || hasAudio(index))return;
            removeInvalid(index);
            if(index<0 || index>=total || clip.pcm.length==0)throw new IOException("Invalid audio");
            init(clip.rate);
            if(dir.getUsableSpace()<32L*1024*1024+clip.pcm.length*2L)throw new IOException("Storage low");
            makeTiming(index,clip.pcm.length).save(timingFile(index));
            if(writeOpus(index,clip))return;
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
                Files.move(temp.toPath(),pcm(index).toPath(),StandardCopyOption.ATOMIC_MOVE);
            }finally{temp.delete();}
        }
    }
    private boolean writeOpus(int index,Clip clip){
        Compressor codec=compressor;if(codec==null)return false;
        File temp=new File(dir,index+".opus.tmp");
        try{
            codec.encode(temp,clip);
            Clip decoded=codec.decode(temp,clip.rate,clip.pcm.length);
            if(decoded.pcm.length!=clip.pcm.length||temp.length()>=clip.pcm.length*2L)return false;
            Files.move(temp.toPath(),opus(index).toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            return true;
        }catch(IOException|RuntimeException ex){return false;}finally{temp.delete();}
    }
    void compressExisting(int index)throws IOException{
        synchronized(MUTEX){
            if(!hasAudio(index))return;
            SpeechTiming old=null;try{old=SpeechTiming.read(timingFile(index));}catch(IOException ignored){}
            if(index<source.size()){
                int samples=old!=null?old.samples:(int)(pcm(index).length()/2);
                if(samples>0){
                    SpeechTiming fresh=makeTiming(index,samples);
                    if(old==null||old.starts.length==0)fresh.save(timingFile(index));
                    else if(!Objects.equals(old.scene,fresh.scene))new SpeechTiming(old.samples,old.starts,old.ends,old.at,fresh.scene,old.exact).save(timingFile(index));
                }
            }
            if(compressor==null||!pcm(index).isFile()||(opus(index).isFile()&&opus(index).length()>0))return;
            removeInvalid(index);
            Clip clip=read(index);if(clip==null)return;
            if(!timingFile(index).isFile())makeTiming(index,clip.pcm.length).save(timingFile(index));
            if(writeOpus(index,clip))pcm(index).delete();
        }
    }
    Clip read(int index)throws IOException{
        if(!hasAudio(index))return null;
        if(hz==0)hz=new Recording(dir).hz;
        if(opus(index).isFile()&&opus(index).length()>0){
            try{if(compressor==null)throw new IOException("Opus decoder unavailable");return compressor.decode(opus(index),hz,SpeechTiming.read(timingFile(index)).samples);}
            catch(IOException e){if(!pcm(index).isFile())throw e;}
        }
        byte[] raw;
        try{raw=Files.readAllBytes(pcm(index).toPath());}
        catch(NoSuchFileException e){if(opus(index).isFile()&&compressor!=null)return compressor.decode(opus(index),hz,SpeechTiming.read(timingFile(index)).samples);throw e;}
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
        long length=pcmBytes(order);
        if(length==0 || length>0xffffffffL-36)throw new IOException("WAV must be between 1 byte and 4 GB");
        ByteBuffer h=ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        h.putInt(0x46464952).putInt((int)(36+length)).putInt(0x45564157).putInt(0x20746d66).putInt(16);
        h.putShort((short)1).putShort((short)1).putInt(hz).putInt(2*hz).putShort((short)2).putShort((short)16);
        h.putInt(0x61746164).putInt((int)length);out.write(h.array());
        for(int i:order){if(!opus(i).isFile()||opus(i).length()==0)Files.copy(pcm(i).toPath(),out);else{Clip clip=read(i);ByteBuffer b=ByteBuffer.allocate(32768).order(ByteOrder.LITTLE_ENDIAN);for(int j=0;j<clip.pcm.length;j+=16384){int count=Math.min(16384,clip.pcm.length-j);b.clear();for(int k=0;k<count;k++)b.putShort(clip.pcm[j+k]);out.write(b.array(),0,count*2);}}}
    }
}

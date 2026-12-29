package app.folio;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** Versioned vector ink. Each file belongs to one book and one stable text or PDF location. */
final class InkStore {
    static final int MAGIC=0x46494e01,MAX_STROKES=600,MAX_POINTS=30000;
    static final ExecutorService IO=NoteStore.IO;
    static final Map<String,List<Stroke>> pending=new ConcurrentHashMap<>();
    static final class Stroke {
        final int color;final float width;final boolean marker;final float[] points;
        Stroke(int color,float width,boolean marker,float[] points){this.color=color;this.width=width;this.marker=marker;this.points=points.clone();}
    }
    static String key(String book,String kind,int index,String quote){
        if(!book.matches("sample|cast-demo-en\\.txt|cast-demo-es\\.txt|[0-9a-fA-F-]{36}")||!kind.matches("text|pdf")||index<0)throw new IllegalArgumentException("Invalid drawing location");
        String signature=UUID.nameUUIDFromBytes(quote.getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
        return book+"_"+kind+"_"+index+"_"+signature+".ink";
    }
    static boolean validName(String name){return name.matches("(sample|cast-demo-en\\.txt|cast-demo-es\\.txt|[0-9a-fA-F-]{36})_(text|pdf)_[0-9]{1,8}_[0-9a-fA-F-]{36}\\.ink");}
    static File file(File root,String key){if(!validName(key))throw new IllegalArgumentException("Invalid drawing name");return new File(new File(root,"ink"),key);}
    static List<Stroke> load(File root,String key)throws IOException{
        File f=file(root,key);List<Stroke> queued=pending.get(f.getAbsolutePath());if(queued!=null)return new ArrayList<>(queued);
        return f.isFile()?read(f):new ArrayList<>();
    }
    static List<Stroke> read(File f)throws IOException{
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(f)))){
            if(in.readInt()!=MAGIC)throw new IOException("Unknown drawing format");
            int count=in.readInt(),total=0;if(count<0||count>MAX_STROKES)throw new IOException("Invalid drawing");
            List<Stroke> result=new ArrayList<>();
            for(int i=0;i<count;i++){
                int color=in.readInt();float width=in.readFloat();boolean marker=in.readBoolean();int size=in.readInt();
                if(!Float.isFinite(width)||width<=0||width>.2f||size<2||size%2!=0||size>MAX_POINTS*2||(total+=size/2)>MAX_POINTS)throw new IOException("Invalid stroke");
                float[] points=new float[size];for(int j=0;j<size;j++){float x=in.readFloat();if(!Float.isFinite(x)||x<0||x>1)throw new IOException("Invalid point");points[j]=x;}
                result.add(new Stroke(color,width,marker,points));
            }
            if(in.read()!=-1)throw new IOException("Unexpected drawing data");return result;
        }
    }
    static void write(File root,String key,List<Stroke> strokes)throws IOException{
        File f=file(root,key),dir=f.getParentFile();if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Drawing storage unavailable");
        if(strokes.isEmpty()){Files.deleteIfExists(f.toPath());return;}
        if(strokes.size()>MAX_STROKES)throw new IOException("Drawing too large");
        File temp=File.createTempFile("ink-",".tmp",dir);
        try{
            try(FileOutputStream stream=new FileOutputStream(temp);DataOutputStream out=new DataOutputStream(new BufferedOutputStream(stream))){
                out.writeInt(MAGIC);out.writeInt(strokes.size());int total=0;
                for(Stroke s:strokes){if(!Float.isFinite(s.width)||s.width<=0||s.width>.2f||s.points.length<2||s.points.length%2!=0||(total+=s.points.length/2)>MAX_POINTS)throw new IOException("Drawing too large or invalid");
                    out.writeInt(s.color);out.writeFloat(s.width);out.writeBoolean(s.marker);out.writeInt(s.points.length);
                    for(float point:s.points){if(!Float.isFinite(point)||point<0||point>1)throw new IOException("Invalid point");out.writeFloat(point);}
                }out.flush();stream.getFD().sync();
            }
            Files.move(temp.toPath(),f.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{temp.delete();}
    }
    static void save(File root,String key,List<Stroke> strokes,java.util.function.Consumer<IOException> done){
        List<Stroke> copy=Collections.unmodifiableList(new ArrayList<>(strokes));String path=file(root,key).getAbsolutePath();pending.put(path,copy);
        IO.execute(()->{IOException error=null;try{write(root,key,copy);}catch(IOException e){error=e;}finally{if(error==null)pending.remove(path,copy);}done.accept(error);});
    }
    static List<String> locations(File root,String book){
        Set<String> names=new TreeSet<>();File dir=new File(root,"ink");String[] files=dir.list();
        if(files!=null)for(String name:files)if(validName(name)&&name.startsWith(book+"_"))names.add(name);
        String prefix=dir.getAbsolutePath()+File.separator;
        for(Map.Entry<String,List<Stroke>> e:pending.entrySet())if(e.getKey().startsWith(prefix)){String name=e.getKey().substring(prefix.length());if(name.startsWith(book+"_")&&validName(name)){if(e.getValue().isEmpty())names.remove(name);else names.add(name);}}
        return new ArrayList<>(names);
    }
}
